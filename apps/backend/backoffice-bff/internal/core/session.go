// Package core concentra a sessão do painel, sem dependência de runtime nem de
// provedor de identidade.
package core

import (
	"context"
	"errors"
	"fmt"
	"strings"
	"time"
)

var ErrUnauthenticated = errors.New("sessão ausente ou expirada")

// WHY: a pessoa desativada ainda tem token válido, e o access a recusa com 403
// `person_inactive`. Embrulha ErrUnauthenticated para a sessão ser encerrada
// como a de quem não está logado, mas é distinta dele porque a renovação do
// token não adianta e o erro tem de sair de Current em vez de virar
// AuthorizationError.
var ErrPersonInactive = fmt.Errorf("%w: pessoa desativada", ErrUnauthenticated)

// WHY: a recusa da renovação pelo provedor (refresh token inválido, expirado,
// revogado ou de pessoa desativada) encerra a sessão, ao contrário do 401 do
// access para um token recém-renovado, que é problema de autorização do lado
// dele. O marcador separa os dois, porque ambos chegam como ErrUnauthenticated,
// e diz ao entrypoint que a sessão acabou no provedor.
var ErrRenewalRefused = errors.New("renovação recusada pelo provedor")

// NOTE: o access token é opaco para o BFF e segue para a API de domínio, que o
// valida; o ID token é o que diz ao BFF quem está logado (ADR 0021).
type Tokens struct {
	AccessToken  string
	RefreshToken string
	IDToken      string
	ExpiresIn    time.Duration
}

type Profile struct {
	Subject string
	Email   string
	Name    string
}

// SessionRenewer é a porta que renova e revoga a sessão no provedor de
// identidade.
//
// NOTE: Refresh devolve ErrUnauthenticated quando o provedor recusa o refresh
// token.
type SessionRenewer interface {
	Refresh(ctx context.Context, refreshToken string) (Tokens, error)
	Revoke(ctx context.Context, refreshToken string) error
}

// IdentityVerifier é a porta que confere o ID token e diz quem está logado.
//
// NOTE: Identify devolve ErrUnauthenticated quando o token não vale.
type IdentityVerifier interface {
	Identify(ctx context.Context, idToken string) (Profile, error)
}

// Authorization é o que a pessoa pode fazer, como a API de autorização
// informa: o ID interno dela, se administra a plataforma, as permissões em cada
// workspace e os últimos que ela abriu, do mais novo ao mais antigo.
//
// NOTE: PersonID é o ID da pessoa no access, o mesmo que os outros serviços
// gravam como autor; o `sub` do provedor não serve de chave de dado de negócio
// (rule services-bff).
type Authorization struct {
	PersonID           string
	PlatformAdmin      bool
	Workspaces         []WorkspaceAccess
	RecentWorkspaceIDs []string
}

type WorkspaceAccess struct {
	ID          string
	Name        string
	Permissions []string
}

// Authorizations é a porta da API de autorização. Quem decide o que a pessoa
// pode fazer é a API; o BFF só repassa (rule services-bff).
//
// NOTE: Of devolve ErrUnauthenticated quando a API recusa o access token.
type Authorizations interface {
	Of(ctx context.Context, accessToken string) (Authorization, error)
}

type LoginResult struct {
	Tokens   Tokens
	ReturnTo string
}

type SessionTokens struct {
	AccessToken  string
	IDToken      string
	RefreshToken string
}

// NOTE: Renewed vem preenchido quando os tokens foram renovados e os cookies
// precisam ser regravados.
//
// WHY: a falha da API de autorização não derruba a sessão; ela volta em
// AuthorizationError para o entrypoint registrar e responder que a autorização
// está indisponível, e a pessoa segue logada.
type CurrentSession struct {
	Profile            Profile
	Authorization      Authorization
	AuthorizationError error
	Renewed            *Tokens
}

type Sessions struct {
	renewer        SessionRenewer
	identity       IdentityVerifier
	authorizations Authorizations
}

func NewSessions(renewer SessionRenewer, identity IdentityVerifier, authorizations Authorizations) *Sessions {
	return &Sessions{renewer: renewer, identity: identity, authorizations: authorizations}
}

// Current devolve o perfil e a autorização de quem está logado, e renova os
// tokens quando o ID token ou o access token não vale mais.
func (s *Sessions) Current(ctx context.Context, tokens SessionTokens) (CurrentSession, error) {
	session, err := s.Identified(ctx, tokens)
	if err != nil {
		return CurrentSession{}, err
	}
	return s.authorized(ctx, session, tokens)
}

// Identified devolve só o perfil de quem está logado, sem consultar a
// autorização, e renova os tokens quando o ID token não vale mais.
func (s *Sessions) Identified(ctx context.Context, tokens SessionTokens) (CurrentSession, error) {
	if tokens.IDToken != "" {
		profile, err := s.identity.Identify(ctx, tokens.IDToken)
		if err == nil {
			return CurrentSession{Profile: profile}, nil
		}
		if !errors.Is(err, ErrUnauthenticated) {
			return CurrentSession{}, fmt.Errorf("identificar a sessão: %w", err)
		}
	}
	if tokens.RefreshToken == "" {
		return CurrentSession{}, ErrUnauthenticated
	}

	renewed, err := s.renew(ctx, tokens.RefreshToken)
	if err != nil {
		return CurrentSession{}, fmt.Errorf("renovar tokens: %w", err)
	}

	profile, err := s.identity.Identify(ctx, renewed.IDToken)
	if err != nil {
		return CurrentSession{}, fmt.Errorf("identificar a sessão renovada: %w", err)
	}
	return CurrentSession{Profile: profile, Renewed: &renewed}, nil
}

func (s *Sessions) authorized(ctx context.Context, session CurrentSession, tokens SessionTokens) (CurrentSession, error) {
	accessToken := tokens.AccessToken
	if session.Renewed != nil {
		accessToken = session.Renewed.AccessToken
	}
	authorization, err := s.authorizations.Of(ctx, accessToken)
	renewable := errors.Is(err, ErrUnauthenticated) && !errors.Is(err, ErrPersonInactive)
	if renewable && session.Renewed == nil && tokens.RefreshToken != "" {
		authorization, err = s.authorizedAfterRenewal(ctx, &session, tokens.RefreshToken)
	}
	if errors.Is(err, ErrPersonInactive) || errors.Is(err, ErrRenewalRefused) {
		return CurrentSession{}, err
	}
	if err != nil {
		session.AuthorizationError = fmt.Errorf("consultar a autorização: %w", err)
		return session, nil
	}
	session.Authorization = authorization
	return session, nil
}

// WHY: o access token pode vencer antes do ID token; uma renovação, uma única
// vez, evita deixar sem permissões quem ainda tem sessão válida.
func (s *Sessions) authorizedAfterRenewal(ctx context.Context, session *CurrentSession, refreshToken string) (Authorization, error) {
	renewed, err := s.renew(ctx, refreshToken)
	if err != nil {
		return Authorization{}, fmt.Errorf("renovar o access token: %w", err)
	}
	session.Renewed = &renewed
	return s.authorizations.Of(ctx, renewed.AccessToken)
}

func (s *Sessions) renew(ctx context.Context, refreshToken string) (Tokens, error) {
	renewed, err := s.renewer.Refresh(ctx, refreshToken)
	if errors.Is(err, ErrUnauthenticated) {
		return Tokens{}, fmt.Errorf("%w: %w", ErrRenewalRefused, err)
	}
	if err != nil {
		return Tokens{}, err
	}
	return keepingRefreshToken(renewed, refreshToken), nil
}

// End revoga a sessão no provedor.
//
// NOTE: sem refresh token não há o que revogar. A falha não impede o sair: quem
// chama apaga os cookies de qualquer forma e a registra.
func (s *Sessions) End(ctx context.Context, refreshToken string) error {
	if refreshToken == "" {
		return nil
	}
	return s.renewer.Revoke(ctx, refreshToken)
}

// WHY: o provedor pode renovar sem devolver outro refresh token; o atual
// continua valendo.
func keepingRefreshToken(renewed Tokens, current string) Tokens {
	if renewed.RefreshToken == "" {
		renewed.RefreshToken = current
	}
	return renewed
}

const panelHome = "/"

// WHY: o destino vem da URL; aceitar endereço absoluto, `//host` ou `/\host`
// deixaria um link de login levar a pessoa para outro site depois de entrar.
func safeReturnTo(returnTo string) string {
	if !isPanelPath(returnTo) {
		return panelHome
	}
	return returnTo
}

func isPanelPath(path string) bool {
	if !strings.HasPrefix(path, "/") {
		return false
	}
	if strings.HasPrefix(path, "//") || strings.HasPrefix(path, `/\`) {
		return false
	}
	return !hasControlCharacter(path)
}

func hasControlCharacter(text string) bool {
	for _, char := range text {
		if char < ' ' || char == 0x7f {
			return true
		}
	}
	return false
}
