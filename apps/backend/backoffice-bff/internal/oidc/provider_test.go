package oidc

import (
	"context"
	"crypto/rand"
	"crypto/rsa"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"sync"
	"testing"
	"time"

	"github.com/go-jose/go-jose/v4"
	"github.com/go-jose/go-jose/v4/jwt"

	"apps/backend/backoffice-bff/internal/core"
)

const (
	clientID  = "client-1"
	keyID     = "key-1"
	issuerURI = "/pool"
)

var signingKey = sync.OnceValue(func() *rsa.PrivateKey {
	key, err := rsa.GenerateKey(rand.Reader, 2048)
	if err != nil {
		panic(err)
	}
	return key
})

// NOTE: publicBase é a origem que o emissor anuncia; por padrão, a do servidor.
type fakeIssuer struct {
	server     *httptest.Server
	publicBase string

	discoveryStatus int
	discoveryCalls  int
	announcedIssuer string
}

func newFakeIssuer(t *testing.T) *fakeIssuer {
	t.Helper()
	issuer := &fakeIssuer{
		discoveryStatus: http.StatusOK,
	}
	mux := http.NewServeMux()
	mux.HandleFunc("GET "+issuerURI+"/.well-known/openid-configuration", issuer.discovery)
	mux.HandleFunc("GET "+issuerURI+"/jwks", issuer.keys)
	issuer.server = httptest.NewServer(mux)
	t.Cleanup(issuer.server.Close)
	issuer.publicBase = issuer.server.URL
	return issuer
}

func (f *fakeIssuer) issuer() string {
	return f.publicBase + issuerURI
}

func (f *fakeIssuer) discovery(w http.ResponseWriter, _ *http.Request) {
	f.discoveryCalls++
	metadata := map[string]string{
		"issuer":   f.issuer(),
		"jwks_uri": f.issuer() + "/jwks",
	}
	if f.announcedIssuer != "" {
		metadata["issuer"] = f.announcedIssuer
	}
	w.Header().Set("content-type", "application/json")
	w.WriteHeader(f.discoveryStatus)
	_ = json.NewEncoder(w).Encode(metadata)
}

func (f *fakeIssuer) keys(w http.ResponseWriter, _ *http.Request) {
	w.Header().Set("content-type", "application/json")
	_ = json.NewEncoder(w).Encode(jose.JSONWebKeySet{Keys: []jose.JSONWebKey{
		{Key: &signingKey().PublicKey, KeyID: keyID, Algorithm: string(jose.RS256), Use: "sig"},
	}})
}

type idTokenClaims struct {
	jwt.Claims
	Email string `json:"email,omitempty"`
	Name  string `json:"name,omitempty"`
}

func (f *fakeIssuer) validClaims() idTokenClaims {
	now := time.Now()
	return idTokenClaims{
		Claims: jwt.Claims{
			Issuer:   f.issuer(),
			Subject:  "sub-1",
			Audience: jwt.Audience{clientID},
			IssuedAt: jwt.NewNumericDate(now),
			Expiry:   jwt.NewNumericDate(now.Add(time.Hour)),
		},
		Email: "ana@example.com",
		Name:  "Ana",
	}
}

func signedWith(t *testing.T, key *rsa.PrivateKey, claims idTokenClaims) string {
	t.Helper()
	signer, err := jose.NewSigner(
		jose.SigningKey{Algorithm: jose.RS256, Key: jose.JSONWebKey{Key: key, KeyID: keyID}},
		(&jose.SignerOptions{}).WithType("JWT"),
	)
	if err != nil {
		t.Fatalf("montar o assinador: %v", err)
	}
	raw, err := jwt.Signed(signer).Claims(claims).Serialize()
	if err != nil {
		t.Fatalf("assinar o token: %v", err)
	}
	return raw
}

func (f *fakeIssuer) idToken(t *testing.T) string {
	t.Helper()
	return signedWith(t, signingKey(), f.validClaims())
}

func (f *fakeIssuer) provider(change func(*Config)) *Provider {
	config := Config{
		Issuer:   f.issuer(),
		ClientID: clientID,
	}
	if change != nil {
		change(&config)
	}
	return NewProvider(config, &http.Client{Timeout: 2 * time.Second})
}

func identify(t *testing.T, issuer *fakeIssuer, provider *Provider) error {
	t.Helper()
	_, err := provider.Identify(context.Background(), issuer.idToken(t))
	return err
}

func TestDescobertaERequisitadaUmaVezEGuardada(t *testing.T) {
	issuer := newFakeIssuer(t)
	provider := issuer.provider(nil)

	for range 3 {
		if err := identify(t, issuer, provider); err != nil {
			t.Fatalf("erro inesperado: %v", err)
		}
	}

	if issuer.discoveryCalls != 1 {
		t.Fatalf("esperava 1 descoberta, foram %d", issuer.discoveryCalls)
	}
}

func TestDescobertaComFalhaNaoEGuardadaNemEncerraASessao(t *testing.T) {
	issuer := newFakeIssuer(t)
	provider := issuer.provider(nil)
	issuer.discoveryStatus = http.StatusServiceUnavailable

	err := identify(t, issuer, provider)

	if err == nil || errors.Is(err, core.ErrUnauthenticated) {
		t.Fatalf("provedor fora do ar não é recusa de credencial: %v", err)
	}
	issuer.discoveryStatus = http.StatusOK
	if err := identify(t, issuer, provider); err != nil {
		t.Fatalf("a segunda tentativa deveria descobrir de novo: %v", err)
	}
}

func TestDescobertaRecusaOutroEmissor(t *testing.T) {
	issuer := newFakeIssuer(t)
	issuer.announcedIssuer = "https://outro.example"

	err := identify(t, issuer, issuer.provider(nil))

	if err == nil {
		t.Fatal("esperava erro: o documento é de outro emissor")
	}
}

func TestIdentifyDevolveOPerfilDoIDTokenVerificado(t *testing.T) {
	issuer := newFakeIssuer(t)

	profile, err := issuer.provider(nil).Identify(context.Background(), issuer.idToken(t))

	want := core.Profile{Subject: "sub-1", Email: "ana@example.com", Name: "Ana"}
	if err != nil || profile != want {
		t.Fatalf("perfil esperado %+v, recebido %+v, erro %v", want, profile, err)
	}
}

func TestIdentifyTrataTokenQueNaoValeComoSessaoNaoAutenticada(t *testing.T) {
	issuer := newFakeIssuer(t)
	otherKey, _ := rsa.GenerateKey(rand.Reader, 2048)
	expired := issuer.validClaims()
	expired.Expiry = jwt.NewNumericDate(time.Now().Add(-time.Minute))
	otherAudience := issuer.validClaims()
	otherAudience.Audience = jwt.Audience{"outro-client"}
	otherIssuer := issuer.validClaims()
	otherIssuer.Issuer = "https://outro.example"

	cases := map[string]string{
		"vencido":                  signedWith(t, signingKey(), expired),
		"de outro client":          signedWith(t, signingKey(), otherAudience),
		"de outro emissor":         signedWith(t, signingKey(), otherIssuer),
		"assinado por outra chave": signedWith(t, otherKey, issuer.validClaims()),
		"que não é um JWT":         "lixo",
	}
	for name, idToken := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := issuer.provider(nil).Identify(context.Background(), idToken)

			if !errors.Is(err, core.ErrUnauthenticated) {
				t.Fatalf("esperava ErrUnauthenticated, recebido %v", err)
			}
		})
	}
}

func TestBackchannelLevaAsChamadasDoServidorPorOutraOrigem(t *testing.T) {
	issuer := newFakeIssuer(t)
	issuer.publicBase = "http://provedor.publico:4566"
	provider := issuer.provider(func(c *Config) { c.BackchannelBaseURL = issuer.server.URL })

	profile, err := provider.Identify(context.Background(), issuer.idToken(t))

	if err != nil || profile.Subject != "sub-1" {
		t.Fatalf("o token do emissor público deveria ser aceito: %+v, erro %v", profile, err)
	}
}

func TestWithBackchannelMantemOClienteQuandoNaoHaOQueTrocar(t *testing.T) {
	client := &http.Client{}
	cases := map[string]Config{
		"sem origem interna":      {Issuer: "http://publico:4566/pool"},
		"emissor ilegível":        {Issuer: "http://[::1", BackchannelBaseURL: "http://interno:4566"},
		"origem interna ilegível": {Issuer: "http://publico:4566/pool", BackchannelBaseURL: "http://[::1"},
	}
	for name, config := range cases {
		t.Run(name, func(t *testing.T) {
			if withBackchannel(client, config) != client {
				t.Fatal("esperava o mesmo cliente")
			}
		})
	}
}

func TestBackchannelNaoMexeEmRequisicaoParaOutroHost(t *testing.T) {
	other := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusNoContent)
	}))
	t.Cleanup(other.Close)
	client := withBackchannel(&http.Client{}, Config{
		Issuer:             "http://provedor.publico:4566/pool",
		BackchannelBaseURL: "http://127.0.0.1:1",
	})

	response, err := client.Get(other.URL)

	if err != nil || response.StatusCode != http.StatusNoContent {
		t.Fatalf("a requisição a outro host deveria seguir direto: %v", err)
	}
	_ = response.Body.Close()
}
