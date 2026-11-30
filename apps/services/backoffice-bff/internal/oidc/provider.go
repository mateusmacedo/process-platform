// Package oidc é o adaptador do provedor de identidade. O fluxo de código com
// PKCE vem do `golang.org/x/oauth2`, e a descoberta e a verificação do ID token,
// do `github.com/coreos/go-oidc` (ADR 0021).
package oidc

import (
	"context"
	"errors"
	"fmt"
	"net/http"
	"net/url"
	"strings"
	"sync"
	"time"

	"github.com/coreos/go-oidc/v3/oidc"
	"golang.org/x/oauth2"

	"apps/services/backoffice-bff/internal/core"
)

// Config é o que muda de um provedor ou de um ambiente para outro.
//
// NOTE: LogoutURL e RevocationURL só valem quando o emissor não publica
// `end_session_endpoint` nem `revocation_endpoint`. BackchannelBaseURL é a
// origem pela qual o servidor alcança o provedor, quando ela é outra que a do
// navegador.
type Config struct {
	Issuer             string
	ClientID           string
	ClientSecret       string
	RedirectURL        string
	PostLogoutURL      string
	Scopes             []string
	LogoutURL          string
	RevocationURL      string
	BackchannelBaseURL string
}

// NOTE: nenhuma das duas bibliotecas cobre o encerramento da sessão; estes
// endereços são lidos do mesmo documento de descoberta.
type sessionEndEndpoints struct {
	EndSession string `json:"end_session_endpoint"`
	Revocation string `json:"revocation_endpoint"`
}

type discovery struct {
	oauth      oauth2.Config
	verifier   *oidc.IDTokenVerifier
	sessionEnd sessionEndEndpoints
}

type Provider struct {
	config Config
	client *http.Client

	mu         sync.Mutex
	discovered *discovery
}

func NewProvider(config Config, client *http.Client) *Provider {
	return &Provider{config: config, client: withBackchannel(client, config)}
}

// WHY: o contexto que a `go-oidc` recebe na descoberta vale enquanto o conjunto
// de chaves viver; ele leva o cliente HTTP, mas não o cancelamento da
// requisição que disparou a descoberta.
func (p *Provider) libraryContext(ctx context.Context) context.Context {
	return oidc.ClientContext(context.WithoutCancel(ctx), p.client)
}

// WHY: a descoberta é feita uma vez e guardada enquanto o processo viver; uma
// falha não é guardada, para a próxima requisição tentar de novo.
func (p *Provider) discover(ctx context.Context) (*discovery, error) {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.discovered != nil {
		return p.discovered, nil
	}

	provider, err := oidc.NewProvider(p.libraryContext(ctx), p.config.Issuer)
	if err != nil {
		return nil, fmt.Errorf("descoberta do emissor: %w", err)
	}
	var sessionEnd sessionEndEndpoints
	if err := provider.Claims(&sessionEnd); err != nil {
		return nil, fmt.Errorf("ler a descoberta do emissor: %w", err)
	}

	endpoint := provider.Endpoint()
	endpoint.AuthStyle = oauth2.AuthStyleInHeader
	p.discovered = &discovery{
		oauth: oauth2.Config{
			ClientID:     p.config.ClientID,
			ClientSecret: p.config.ClientSecret,
			Endpoint:     endpoint,
			RedirectURL:  p.config.RedirectURL,
			Scopes:       p.config.Scopes,
		},
		verifier:   provider.Verifier(&oidc.Config{ClientID: p.config.ClientID}),
		sessionEnd: sessionEnd,
	}
	return p.discovered, nil
}

func (p *Provider) BeginLogin(ctx context.Context) (core.LoginRedirect, error) {
	found, err := p.discover(ctx)
	if err != nil {
		return core.LoginRedirect{}, err
	}
	state := oauth2.GenerateVerifier()
	codeVerifier := oauth2.GenerateVerifier()
	return core.LoginRedirect{
		State:        state,
		CodeVerifier: codeVerifier,
		URL:          found.oauth.AuthCodeURL(state, oauth2.S256ChallengeOption(codeVerifier)),
	}, nil
}

func (p *Provider) Exchange(ctx context.Context, code, codeVerifier string) (core.Tokens, error) {
	found, err := p.discover(ctx)
	if err != nil {
		return core.Tokens{}, err
	}
	token, err := found.oauth.Exchange(p.libraryContext(ctx), code, oauth2.VerifierOption(codeVerifier))
	if err != nil {
		return core.Tokens{}, rejectedAs(core.ErrInvalidLogin, err)
	}
	return tokensOf(token), nil
}

func (p *Provider) Refresh(ctx context.Context, refreshToken string) (core.Tokens, error) {
	found, err := p.discover(ctx)
	if err != nil {
		return core.Tokens{}, err
	}
	source := found.oauth.TokenSource(p.libraryContext(ctx), &oauth2.Token{RefreshToken: refreshToken})
	token, err := source.Token()
	if err != nil {
		return core.Tokens{}, rejectedAs(core.ErrUnauthenticated, err)
	}
	return tokensOf(token), nil
}

const invalidGrant = "invalid_grant"

// rejectedAs devolve `rejected` quando o provedor recusou o código ou o refresh
// token, e o erro original nos demais casos.
func rejectedAs(rejected, err error) error {
	var retrieveError *oauth2.RetrieveError
	if errors.As(err, &retrieveError) && retrieveError.ErrorCode == invalidGrant {
		return rejected
	}
	return fmt.Errorf("endereço de token: %w", err)
}

func tokensOf(token *oauth2.Token) core.Tokens {
	idToken, _ := token.Extra("id_token").(string)
	return core.Tokens{
		AccessToken:  token.AccessToken,
		RefreshToken: token.RefreshToken,
		IDToken:      idToken,
		ExpiresIn:    time.Duration(token.ExpiresIn) * time.Second,
	}
}

type profileClaims struct {
	Email string `json:"email"`
	Name  string `json:"name"`
}

// WHY: qualquer falha na verificação do ID token vira sessão não autenticada,
// porque o passo seguinte do núcleo é renovar, e a renovação é a checagem que
// vale: ela separa o token vencido do provedor fora do ar.
func (p *Provider) Identify(ctx context.Context, idToken string) (core.Profile, error) {
	found, err := p.discover(ctx)
	if err != nil {
		return core.Profile{}, err
	}
	verified, err := found.verifier.Verify(p.libraryContext(ctx), idToken)
	if err != nil {
		return core.Profile{}, fmt.Errorf("%w: %w", core.ErrUnauthenticated, err)
	}
	var claims profileClaims
	if err := verified.Claims(&claims); err != nil {
		return core.Profile{}, fmt.Errorf("%w: %w", core.ErrUnauthenticated, err)
	}
	return core.Profile{Subject: verified.Subject, Email: claims.Email, Name: claims.Name}, nil
}

// Revoke invalida o refresh token (RFC 7009).
//
// NOTE: sem endereço de revogação conhecido não há o que chamar.
func (p *Provider) Revoke(ctx context.Context, refreshToken string) error {
	found, err := p.discover(ctx)
	if err != nil {
		return err
	}
	endpoint := firstNonEmpty(found.sessionEnd.Revocation, p.config.RevocationURL)
	if endpoint == "" {
		return nil
	}

	form := url.Values{"token": {refreshToken}}
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint, strings.NewReader(form.Encode()))
	if err != nil {
		return fmt.Errorf("montar requisição de revogação: %w", err)
	}
	request.Header.Set("content-type", "application/x-www-form-urlencoded")
	request.SetBasicAuth(url.QueryEscape(p.config.ClientID), url.QueryEscape(p.config.ClientSecret))

	response, err := p.client.Do(request)
	if err != nil {
		return fmt.Errorf("endereço de revogação: %w", err)
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		return fmt.Errorf("endereço de revogação respondeu %d", response.StatusCode)
	}
	return nil
}

func firstNonEmpty(values ...string) string {
	for _, value := range values {
		if value != "" {
			return value
		}
	}
	return ""
}

const (
	standardLogoutReturnParameter = "post_logout_redirect_uri"
	cognitoLogoutReturnParameter  = "logout_uri"
)

// WHY: o encerramento é o que mais varia entre provedores. Quem publica
// `end_session_endpoint` segue o OpenID Connect RP-Initiated Logout; o Cognito
// não publica e usa `logout_uri` no próprio endereço de sair.
func (p *Provider) LogoutURL(ctx context.Context) (string, error) {
	found, err := p.discover(ctx)
	if err != nil {
		return "", err
	}
	if found.sessionEnd.EndSession != "" {
		return p.logoutURL(found.sessionEnd.EndSession, standardLogoutReturnParameter)
	}
	if p.config.LogoutURL != "" {
		return p.logoutURL(p.config.LogoutURL, cognitoLogoutReturnParameter)
	}
	return p.config.PostLogoutURL, nil
}

func (p *Provider) logoutURL(endpoint, returnParameter string) (string, error) {
	target, err := url.Parse(endpoint)
	if err != nil {
		return "", fmt.Errorf("endereço de sair inválido: %w", err)
	}
	query := target.Query()
	query.Set("client_id", p.config.ClientID)
	query.Set(returnParameter, p.config.PostLogoutURL)
	target.RawQuery = query.Encode()
	return target.String(), nil
}
