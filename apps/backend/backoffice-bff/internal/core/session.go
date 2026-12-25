// Package core concentra a sessão do painel, sem dependência de runtime nem de
// provedor de identidade.
package core

import (
	"context"
	"crypto/subtle"
	"errors"
	"fmt"
	"strings"
	"time"
)

var (
	ErrUnauthenticated = errors.New("sessão ausente ou expirada")
	ErrInvalidLogin    = errors.New("retorno de login não corresponde à tentativa")
)

// WHY: a pessoa desativada ainda tem token válido, e o access a recusa com 403
// `person_inactive`. Embrulha ErrUnauthenticated para a sessão ser encerrada
// como a de quem não está logado, mas é distinta dele porque a renovação do
// token não adianta e o erro tem de sair de Current em vez de virar
// AuthorizationError.
var ErrPersonInactive = fmt.Errorf("%w: pessoa desativada", ErrUnauthenticated)

// WHY: a recusa da renovação pelo provedor (refresh token inválido, expirado,
// revogado ou de pessoa desativada) encerra a sessão, ao contrário do 401 do
// access para um token recém-renovado, que é problema de autorização do lado
// dele. O marcador separa os dois, porque ambos chegam como ErrUnauthenticated.
var errRenewalRefused = errors.New("renovação recusada pelo provedor")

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

type LoginRedirect struct {
	State        string
	CodeVerifier string
	URL          string
}

// IdentityProvider é a porta do provedor de identidade. O adaptador fala OAuth
// com código de autorização e PKCE, igual em qualquer provedor (ADR 0021).
type IdentityProvider interface {
	BeginLogin(ctx context.Context) (LoginRedirect, error)
	Exchange(ctx context.Context, code, codeVerifier string) (Tokens, error)
	Refresh(ctx context.Context, refreshToken string) (Tokens, error)
	Identify(ctx context.Context, idToken string) (Profile, error)
	Revoke(ctx context.Context, refreshToken string) error
	LogoutURL(ctx context.Context) (string, error)
}

// Authorization é o que a pessoa pode fazer, como a API de autorização
// informa: o ID interno dela, se administra a plataforma e as permissões em
// cada workspace.
//
// NOTE: PersonID é o ID da pessoa no access, o mesmo que os outros serviços
// gravam como autor; o `sub` do provedor não serve de chave de dado de negócio
// (rule services-bff).
type Authorization struct {
	PersonID      string
	PlatformAdmin bool
	Workspaces    []WorkspaceAccess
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

// LoginAttempt fica no navegador entre a ida ao provedor e o retorno.
type LoginAttempt struct {
	State        string
	CodeVerifier string
	ReturnTo     string
}

type LoginStart struct {
	Attempt     LoginAttempt
	RedirectURL string
}

type LoginReturn struct {
	Attempt LoginAttempt
	State   string
	Code    string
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

// WHY: a falha da revogação não impede o sair; ela volta em RevokeError para o
// entrypoint registrar.
type SessionEnd struct {
	LogoutURL   string
	RevokeError error
}

type Sessions struct {
	provider       IdentityProvider
	authorizations Authorizations
}

func NewSessions(provider IdentityProvider, authorizations Authorizations) *Sessions {
	return &Sessions{provider: provider, authorizations: authorizations}
}

func (s *Sessions) StartLogin(ctx context.Context, returnTo string) (LoginStart, error) {
	redirect, err := s.provider.BeginLogin(ctx)
	if err != nil {
		return LoginStart{}, fmt.Errorf("iniciar login no provedor: %w", err)
	}
	attempt := LoginAttempt{
		State:        redirect.State,
		CodeVerifier: redirect.CodeVerifier,
		ReturnTo:     safeReturnTo(returnTo),
	}
	return LoginStart{Attempt: attempt, RedirectURL: redirect.URL}, nil
}

func (s *Sessions) CompleteLogin(ctx context.Context, login LoginReturn) (LoginResult, error) {
	attempt := login.Attempt
	if attempt.State == "" || attempt.CodeVerifier == "" || login.Code == "" {
		return LoginResult{}, ErrInvalidLogin
	}
	if !sameState(attempt.State, login.State) {
		return LoginResult{}, ErrInvalidLogin
	}

	tokens, err := s.provider.Exchange(ctx, login.Code, attempt.CodeVerifier)
	if err != nil {
		return LoginResult{}, fmt.Errorf("trocar código por tokens: %w", err)
	}
	return LoginResult{Tokens: tokens, ReturnTo: safeReturnTo(attempt.ReturnTo)}, nil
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
		profile, err := s.provider.Identify(ctx, tokens.IDToken)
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

	renewed, err := s.provider.Refresh(ctx, tokens.RefreshToken)
	if err != nil {
		return CurrentSession{}, fmt.Errorf("renovar tokens: %w", err)
	}
	renewed = keepingRefreshToken(renewed, tokens.RefreshToken)

	profile, err := s.provider.Identify(ctx, renewed.IDToken)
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
	if errors.Is(err, ErrPersonInactive) || errors.Is(err, errRenewalRefused) {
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
	renewed, err := s.provider.Refresh(ctx, refreshToken)
	if errors.Is(err, ErrUnauthenticated) {
		return Authorization{}, fmt.Errorf("renovar o access token: %w: %w", errRenewalRefused, err)
	}
	if err != nil {
		return Authorization{}, fmt.Errorf("renovar o access token: %w", err)
	}
	renewed = keepingRefreshToken(renewed, refreshToken)
	session.Renewed = &renewed
	return s.authorizations.Of(ctx, renewed.AccessToken)
}

func (s *Sessions) End(ctx context.Context, refreshToken string) (SessionEnd, error) {
	var revokeError error
	if refreshToken != "" {
		revokeError = s.provider.Revoke(ctx, refreshToken)
	}

	logoutURL, err := s.provider.LogoutURL(ctx)
	if err != nil {
		return SessionEnd{RevokeError: revokeError}, fmt.Errorf("montar endereço de sair: %w", err)
	}
	return SessionEnd{LogoutURL: logoutURL, RevokeError: revokeError}, nil
}

// WHY: tempo constante, para o tempo de resposta não revelar quantos
// caracteres do state estão certos.
func sameState(attempt, returned string) bool {
	return subtle.ConstantTimeCompare([]byte(attempt), []byte(returned)) == 1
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
