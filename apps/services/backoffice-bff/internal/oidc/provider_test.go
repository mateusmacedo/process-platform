package oidc

import (
	"context"
	"crypto/rand"
	"crypto/rsa"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/go-jose/go-jose/v4"
	"github.com/go-jose/go-jose/v4/jwt"
	"golang.org/x/oauth2"

	"apps/services/backoffice-bff/internal/core"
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
	extraMetadata   map[string]string
	announcedIssuer string

	tokenStatus int
	tokenBody   string
	tokenForm   url.Values
	tokenUser   string
	tokenSecret string

	revokeStatus int
	revokedToken string
}

func newFakeIssuer(t *testing.T) *fakeIssuer {
	t.Helper()
	issuer := &fakeIssuer{
		discoveryStatus: http.StatusOK,
		tokenStatus:     http.StatusOK,
		revokeStatus:    http.StatusOK,
		extraMetadata:   map[string]string{},
	}
	mux := http.NewServeMux()
	mux.HandleFunc("GET "+issuerURI+"/.well-known/openid-configuration", issuer.discovery)
	mux.HandleFunc("GET "+issuerURI+"/jwks", issuer.keys)
	mux.HandleFunc("POST /oauth2/token", issuer.token)
	mux.HandleFunc("POST /oauth2/revoke", issuer.revoke)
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
		"issuer":                 f.issuer(),
		"authorization_endpoint": "https://login.example/oauth2/authorize",
		"token_endpoint":         f.publicBase + "/oauth2/token",
		"jwks_uri":               f.issuer() + "/jwks",
	}
	if f.announcedIssuer != "" {
		metadata["issuer"] = f.announcedIssuer
	}
	for name, value := range f.extraMetadata {
		metadata[name] = value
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

func (f *fakeIssuer) token(w http.ResponseWriter, r *http.Request) {
	_ = r.ParseForm()
	f.tokenForm = r.PostForm
	f.tokenUser, f.tokenSecret, _ = r.BasicAuth()
	w.Header().Set("content-type", "application/json")
	w.WriteHeader(f.tokenStatus)
	_, _ = w.Write([]byte(f.tokenBody))
}

func (f *fakeIssuer) revoke(w http.ResponseWriter, r *http.Request) {
	_ = r.ParseForm()
	f.revokedToken = r.PostForm.Get("token")
	w.WriteHeader(f.revokeStatus)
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

func (f *fakeIssuer) respondWithTokens(t *testing.T, refreshToken string) {
	t.Helper()
	body := map[string]any{
		"access_token": "access",
		"token_type":   "Bearer",
		"expires_in":   3600,
		"id_token":     f.idToken(t),
	}
	if refreshToken != "" {
		body["refresh_token"] = refreshToken
	}
	encoded, _ := json.Marshal(body)
	f.tokenBody = string(encoded)
}

func (f *fakeIssuer) provider(change func(*Config)) *Provider {
	config := Config{
		Issuer:        f.issuer(),
		ClientID:      clientID,
		ClientSecret:  "s3cr3t/+",
		RedirectURL:   "https://painel.example/auth/callback",
		PostLogoutURL: "https://painel.example/entrar",
		Scopes:        []string{"openid", "email"},
	}
	if change != nil {
		change(&config)
	}
	return NewProvider(config, &http.Client{Timeout: 2 * time.Second})
}

func TestBeginLoginMontaOEnderecoDoFluxoDeCodigoComPKCE(t *testing.T) {
	issuer := newFakeIssuer(t)

	redirect, err := issuer.provider(nil).BeginLogin(context.Background())

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	target, _ := url.Parse(redirect.URL)
	if target.Host != "login.example" || target.Path != "/oauth2/authorize" {
		t.Fatalf("endereço de autorização inesperado: %s", redirect.URL)
	}
	want := map[string]string{
		"response_type":         "code",
		"client_id":             clientID,
		"redirect_uri":          "https://painel.example/auth/callback",
		"scope":                 "openid email",
		"state":                 redirect.State,
		"code_challenge":        oauth2.S256ChallengeFromVerifier(redirect.CodeVerifier),
		"code_challenge_method": "S256",
	}
	for name, value := range want {
		if got := target.Query().Get(name); got != value {
			t.Errorf("%s = %q, esperado %q", name, got, value)
		}
	}
	if redirect.State == "" || redirect.State == redirect.CodeVerifier {
		t.Fatalf("state e verifier deveriam ser valores aleatórios distintos: %+v", redirect)
	}
	if strings.Contains(redirect.URL, redirect.CodeVerifier) {
		t.Fatal("o verifier não pode ir para o provedor na ida")
	}
}

func TestDescobertaERequisitadaUmaVezEGuardada(t *testing.T) {
	issuer := newFakeIssuer(t)
	provider := issuer.provider(nil)

	for range 3 {
		if _, err := provider.BeginLogin(context.Background()); err != nil {
			t.Fatalf("erro inesperado: %v", err)
		}
	}

	if issuer.discoveryCalls != 1 {
		t.Fatalf("esperava 1 descoberta, foram %d", issuer.discoveryCalls)
	}
}

func TestDescobertaComFalhaNaoEGuardada(t *testing.T) {
	issuer := newFakeIssuer(t)
	provider := issuer.provider(nil)
	issuer.discoveryStatus = http.StatusServiceUnavailable

	if _, err := provider.BeginLogin(context.Background()); err == nil {
		t.Fatal("esperava erro com a descoberta fora do ar")
	}
	issuer.discoveryStatus = http.StatusOK

	if _, err := provider.BeginLogin(context.Background()); err != nil {
		t.Fatalf("a segunda tentativa deveria descobrir de novo: %v", err)
	}
}

func TestDescobertaRecusaOutroEmissor(t *testing.T) {
	issuer := newFakeIssuer(t)
	issuer.announcedIssuer = "https://outro.example"

	if _, err := issuer.provider(nil).BeginLogin(context.Background()); err == nil {
		t.Fatal("esperava erro: o documento é de outro emissor")
	}
}

func TestSemADescobertaNenhumaOperacaoSegue(t *testing.T) {
	provider := newFakeIssuer(t).provider(func(c *Config) { c.Issuer = "http://127.0.0.1:1/pool" })

	checks := map[string]error{}
	_, checks["iniciar login"] = provider.BeginLogin(context.Background())
	_, checks["trocar"] = provider.Exchange(context.Background(), "code", "verifier")
	_, checks["renovar"] = provider.Refresh(context.Background(), "refresh")
	_, checks["identificar"] = provider.Identify(context.Background(), "id")
	checks["revogar"] = provider.Revoke(context.Background(), "refresh")
	_, checks["sair"] = provider.LogoutURL(context.Background())

	for operation, err := range checks {
		if err == nil {
			t.Errorf("%s deveria falhar sem a descoberta", operation)
		}
		if errors.Is(err, core.ErrUnauthenticated) || errors.Is(err, core.ErrInvalidLogin) {
			t.Errorf("%s: provedor fora do ar não é recusa de credencial: %v", operation, err)
		}
	}
}

func TestExchangeTrocaOCodigoComoClientConfidencial(t *testing.T) {
	issuer := newFakeIssuer(t)
	issuer.respondWithTokens(t, "refresh")

	tokens, err := issuer.provider(nil).Exchange(context.Background(), "code-1", "verifier-1")

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if tokens.AccessToken != "access" || tokens.RefreshToken != "refresh" || tokens.ExpiresIn != time.Hour {
		t.Fatalf("tokens inesperados: %+v", tokens)
	}
	if tokens.IDToken == "" {
		t.Fatal("o ID token deveria vir junto")
	}
	wantForm := url.Values{
		"grant_type":    {"authorization_code"},
		"code":          {"code-1"},
		"redirect_uri":  {"https://painel.example/auth/callback"},
		"code_verifier": {"verifier-1"},
	}
	if issuer.tokenForm.Encode() != wantForm.Encode() {
		t.Fatalf("formulário inesperado: %v", issuer.tokenForm)
	}
	if issuer.tokenUser != clientID || issuer.tokenSecret != url.QueryEscape("s3cr3t/+") {
		t.Fatalf("autenticação do client inesperada: %q %q", issuer.tokenUser, issuer.tokenSecret)
	}
}

func TestTokenTraduzARecusaDoProvedor(t *testing.T) {
	issuer := newFakeIssuer(t)
	issuer.tokenStatus = http.StatusBadRequest
	issuer.tokenBody = `{"error":"invalid_grant","error_description":"detalhe interno"}`
	provider := issuer.provider(nil)

	_, exchangeError := provider.Exchange(context.Background(), "code", "verifier")
	_, refreshError := provider.Refresh(context.Background(), "refresh")

	if !errors.Is(exchangeError, core.ErrInvalidLogin) {
		t.Fatalf("código recusado deveria ser ErrInvalidLogin, recebido %v", exchangeError)
	}
	if !errors.Is(refreshError, core.ErrUnauthenticated) {
		t.Fatalf("refresh recusado deveria ser ErrUnauthenticated, recebido %v", refreshError)
	}
}

func TestRefreshRenovaSemExigirOutroRefreshToken(t *testing.T) {
	issuer := newFakeIssuer(t)
	issuer.respondWithTokens(t, "")

	tokens, err := issuer.provider(nil).Refresh(context.Background(), "refresh-1")

	if err != nil || tokens.AccessToken != "access" || tokens.IDToken == "" {
		t.Fatalf("renovação inesperada: %+v, erro %v", tokens, err)
	}
	if issuer.tokenForm.Get("grant_type") != "refresh_token" || issuer.tokenForm.Get("refresh_token") != "refresh-1" {
		t.Fatalf("formulário inesperado: %v", issuer.tokenForm)
	}
}

func TestTokenFalhaSemSerRecusaDeCredencial(t *testing.T) {
	cases := map[string]func(*fakeIssuer){
		"erro do servidor": func(f *fakeIssuer) { f.tokenStatus = http.StatusInternalServerError },
		"client recusado": func(f *fakeIssuer) {
			f.tokenStatus = http.StatusUnauthorized
			f.tokenBody = `{"error":"invalid_client"}`
		},
		"corpo que não é JSON": func(f *fakeIssuer) { f.tokenBody = "<html>" },
	}
	for name, change := range cases {
		t.Run(name, func(t *testing.T) {
			issuer := newFakeIssuer(t)
			change(issuer)

			_, err := issuer.provider(nil).Refresh(context.Background(), "refresh")

			if err == nil || errors.Is(err, core.ErrUnauthenticated) {
				t.Fatalf("esperava falha do provedor, recebido %v", err)
			}
		})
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

func TestRevokeUsaOEnderecoPublicadoOuOConfigurado(t *testing.T) {
	cases := map[string]func(*fakeIssuer, *Config){
		"publicado na descoberta": func(f *fakeIssuer, _ *Config) {
			f.extraMetadata["revocation_endpoint"] = f.server.URL + "/oauth2/revoke"
		},
		"configurado": func(f *fakeIssuer, c *Config) { c.RevocationURL = f.server.URL + "/oauth2/revoke" },
	}
	for name, setup := range cases {
		t.Run(name, func(t *testing.T) {
			issuer := newFakeIssuer(t)
			provider := issuer.provider(func(c *Config) { setup(issuer, c) })

			if err := provider.Revoke(context.Background(), "refresh-1"); err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			if issuer.revokedToken != "refresh-1" {
				t.Fatalf("token revogado inesperado: %q", issuer.revokedToken)
			}
		})
	}
}

func TestRevokeSemEnderecoNaoChamaOProvedor(t *testing.T) {
	issuer := newFakeIssuer(t)

	if err := issuer.provider(nil).Revoke(context.Background(), "refresh"); err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if issuer.revokedToken != "" {
		t.Fatal("não deveria chamar a revogação")
	}
}

func TestRevokeFalha(t *testing.T) {
	cases := map[string]func(*fakeIssuer, *Config){
		"provedor recusa": func(f *fakeIssuer, c *Config) {
			c.RevocationURL = f.server.URL + "/oauth2/revoke"
			f.revokeStatus = http.StatusBadRequest
		},
		"endereço inválido":   func(_ *fakeIssuer, c *Config) { c.RevocationURL = "http://[::1" },
		"endereço fora do ar": func(_ *fakeIssuer, c *Config) { c.RevocationURL = "http://127.0.0.1:1/revoke" },
	}
	for name, setup := range cases {
		t.Run(name, func(t *testing.T) {
			issuer := newFakeIssuer(t)
			provider := issuer.provider(func(c *Config) { setup(issuer, c) })

			if err := provider.Revoke(context.Background(), "refresh"); err == nil {
				t.Fatal("esperava erro")
			}
		})
	}
}

func TestLogoutURLSegueOQueOProvedorOferece(t *testing.T) {
	cases := map[string]struct {
		setup func(*fakeIssuer, *Config)
		want  string
	}{
		"end_session_endpoint publicado": {
			func(f *fakeIssuer, _ *Config) {
				f.extraMetadata["end_session_endpoint"] = "https://login.example/logout"
			},
			"https://login.example/logout?client_id=client-1&post_logout_redirect_uri=https%3A%2F%2Fpainel.example%2Fentrar",
		},
		"endereço de sair configurado": {
			func(_ *fakeIssuer, c *Config) { c.LogoutURL = "https://login.example/logout" },
			"https://login.example/logout?client_id=client-1&logout_uri=https%3A%2F%2Fpainel.example%2Fentrar",
		},
		"sem endereço de sair": {
			func(*fakeIssuer, *Config) {},
			"https://painel.example/entrar",
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			issuer := newFakeIssuer(t)
			provider := issuer.provider(func(c *Config) { test.setup(issuer, c) })

			got, err := provider.LogoutURL(context.Background())

			if err != nil || got != test.want {
				t.Fatalf("esperado %q, recebido %q, erro %v", test.want, got, err)
			}
		})
	}
}

func TestLogoutURLRecusaEnderecoInvalido(t *testing.T) {
	issuer := newFakeIssuer(t)
	provider := issuer.provider(func(c *Config) { c.LogoutURL = "http://[::1" })

	if _, err := provider.LogoutURL(context.Background()); err == nil {
		t.Fatal("esperava erro")
	}
}

func TestBackchannelLevaAsChamadasDoServidorPorOutraOrigem(t *testing.T) {
	issuer := newFakeIssuer(t)
	issuer.publicBase = "http://provedor.publico:4566"
	issuer.respondWithTokens(t, "refresh")
	provider := issuer.provider(func(c *Config) { c.BackchannelBaseURL = issuer.server.URL })

	redirect, beginError := provider.BeginLogin(context.Background())
	tokens, exchangeError := provider.Exchange(context.Background(), "code", "verifier")
	profile, identifyError := provider.Identify(context.Background(), tokens.IDToken)

	if beginError != nil || exchangeError != nil || identifyError != nil {
		t.Fatalf("erros inesperados: %v, %v, %v", beginError, exchangeError, identifyError)
	}
	if !strings.HasPrefix(redirect.URL, "https://login.example/") {
		t.Fatalf("o endereço do navegador não pode ser trocado: %s", redirect.URL)
	}
	if profile.Subject != "sub-1" {
		t.Fatalf("o token do emissor público deveria ser aceito: %+v", profile)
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
			if got := withBackchannel(client, config); got != client {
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
