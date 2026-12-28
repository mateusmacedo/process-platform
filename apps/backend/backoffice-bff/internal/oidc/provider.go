// Package oidc confere o ID token do provedor de identidade. A descoberta e a
// verificação vêm do `github.com/coreos/go-oidc` (ADR 0021).
package oidc

import (
	"context"
	"fmt"
	"net/http"
	"sync"

	"github.com/coreos/go-oidc/v3/oidc"

	"apps/backend/backoffice-bff/internal/core"
)

// Config é o que muda de um provedor ou de um ambiente para outro.
//
// NOTE: BackchannelBaseURL é a origem pela qual o servidor alcança o provedor,
// quando ela é outra que a do navegador.
type Config struct {
	Issuer             string
	ClientID           string
	BackchannelBaseURL string
}

type Provider struct {
	config Config
	client *http.Client

	mu       sync.Mutex
	verifier *oidc.IDTokenVerifier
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
func (p *Provider) discover(ctx context.Context) (*oidc.IDTokenVerifier, error) {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.verifier != nil {
		return p.verifier, nil
	}

	provider, err := oidc.NewProvider(p.libraryContext(ctx), p.config.Issuer)
	if err != nil {
		return nil, fmt.Errorf("descoberta do emissor: %w", err)
	}
	p.verifier = provider.Verifier(&oidc.Config{ClientID: p.config.ClientID})
	return p.verifier, nil
}

type profileClaims struct {
	Email string `json:"email"`
	Name  string `json:"name"`
}

// WHY: qualquer falha na verificação do ID token vira sessão não autenticada,
// porque o passo seguinte do núcleo é renovar, e a renovação é a checagem que
// vale: ela separa o token vencido do provedor fora do ar.
func (p *Provider) Identify(ctx context.Context, idToken string) (core.Profile, error) {
	verifier, err := p.discover(ctx)
	if err != nil {
		return core.Profile{}, err
	}
	verified, err := verifier.Verify(p.libraryContext(ctx), idToken)
	if err != nil {
		return core.Profile{}, fmt.Errorf("%w: %w", core.ErrUnauthenticated, err)
	}
	var claims profileClaims
	if err := verified.Claims(&claims); err != nil {
		return core.Profile{}, fmt.Errorf("%w: %w", core.ErrUnauthenticated, err)
	}
	return core.Profile{Subject: verified.Subject, Email: claims.Email, Name: claims.Name}, nil
}
