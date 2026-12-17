package core

import (
	"context"
	"errors"
	"fmt"
	"reflect"
	"testing"
	"time"
)

type fakeProvider struct {
	redirect   LoginRedirect
	beginError error

	exchangedCode     string
	exchangedVerifier string
	exchangeTokens    Tokens
	exchangeError     error

	profiles       map[string]Profile
	identifyErrors map[string]error

	refreshedWith string
	refreshTokens Tokens
	refreshError  error

	revoked     string
	revokeError error
	logoutURL   string
	logoutError error
}

func (f *fakeProvider) BeginLogin(context.Context) (LoginRedirect, error) {
	return f.redirect, f.beginError
}

func (f *fakeProvider) Exchange(_ context.Context, code, codeVerifier string) (Tokens, error) {
	f.exchangedCode = code
	f.exchangedVerifier = codeVerifier
	return f.exchangeTokens, f.exchangeError
}

func (f *fakeProvider) Refresh(_ context.Context, refreshToken string) (Tokens, error) {
	f.refreshedWith = refreshToken
	return f.refreshTokens, f.refreshError
}

func (f *fakeProvider) Identify(_ context.Context, idToken string) (Profile, error) {
	if err := f.identifyErrors[idToken]; err != nil {
		return Profile{}, err
	}
	return f.profiles[idToken], nil
}

func (f *fakeProvider) Revoke(_ context.Context, refreshToken string) error {
	f.revoked = refreshToken
	return f.revokeError
}

func (f *fakeProvider) LogoutURL(context.Context) (string, error) {
	return f.logoutURL, f.logoutError
}

var errProviderDown = errors.New("provedor fora do ar")

type fakeAuthorizations struct {
	byToken map[string]Authorization
	errors  map[string]error
	asked   []string
}

func (f *fakeAuthorizations) Of(_ context.Context, accessToken string) (Authorization, error) {
	f.asked = append(f.asked, accessToken)
	if err := f.errors[accessToken]; err != nil {
		return Authorization{}, err
	}
	return f.byToken[accessToken], nil
}

var errAccessDown = errors.New("access fora do ar")

func TestStartLoginGuardaATentativaComODestinoSeguro(t *testing.T) {
	provider := &fakeProvider{redirect: LoginRedirect{
		State: "state-1", CodeVerifier: "verifier-1", URL: "https://idp.example/authorize",
	}}

	start, err := NewSessions(provider, &fakeAuthorizations{}).StartLogin(context.Background(), "/quadro")

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	want := LoginAttempt{State: "state-1", CodeVerifier: "verifier-1", ReturnTo: "/quadro"}
	if start.Attempt != want || start.RedirectURL != "https://idp.example/authorize" {
		t.Fatalf("início inesperado: %+v", start)
	}
}

func TestStartLoginRepassaAFalhaDoProvedor(t *testing.T) {
	provider := &fakeProvider{beginError: errProviderDown}

	_, err := NewSessions(provider, &fakeAuthorizations{}).StartLogin(context.Background(), "/")

	if !errors.Is(err, errProviderDown) {
		t.Fatalf("esperava a falha do provedor, recebido %v", err)
	}
}

func TestSafeReturnToSoAceitaCaminhoDoPainel(t *testing.T) {
	cases := map[string]string{
		"/processos/tarefas?x=1": "/processos/tarefas?x=1",
		"":                       "/",
		"quadro":                 "/",
		"https://evil.example":   "/",
		"//evil.example":         "/",
		`/\evil.example`:         "/",
		"/quadro\nset-cookie: x": "/",
		"/quadro\x7f":            "/",
	}
	for input, want := range cases {
		if got := safeReturnTo(input); got != want {
			t.Errorf("safeReturnTo(%q) = %q, esperado %q", input, got, want)
		}
	}
}

func validAttempt() LoginAttempt {
	return LoginAttempt{State: "state-1", CodeVerifier: "verifier-1", ReturnTo: "/quadro"}
}

func TestCompleteLoginTrocaOCodigoPelosTokens(t *testing.T) {
	tokens := Tokens{AccessToken: "access", RefreshToken: "refresh", IDToken: "id", ExpiresIn: time.Hour}
	provider := &fakeProvider{exchangeTokens: tokens}

	result, err := NewSessions(provider, &fakeAuthorizations{}).CompleteLogin(context.Background(), LoginReturn{
		Attempt: validAttempt(), State: "state-1", Code: "code-1",
	})

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if result.Tokens != tokens || result.ReturnTo != "/quadro" {
		t.Fatalf("resultado inesperado: %+v", result)
	}
	if provider.exchangedCode != "code-1" || provider.exchangedVerifier != "verifier-1" {
		t.Fatalf("troca com código ou verifier errado: %+v", provider)
	}
}

func TestCompleteLoginRecusaRetornoQueNaoBateComATentativa(t *testing.T) {
	cases := map[string]LoginReturn{
		"sem tentativa":      {State: "state-1", Code: "code-1"},
		"state diferente":    {Attempt: validAttempt(), State: "outro", Code: "code-1"},
		"sem código":         {Attempt: validAttempt(), State: "state-1"},
		"tentativa sem PKCE": {Attempt: LoginAttempt{State: "state-1"}, State: "state-1", Code: "code-1"},
	}
	for name, login := range cases {
		t.Run(name, func(t *testing.T) {
			provider := &fakeProvider{}

			_, err := NewSessions(provider, &fakeAuthorizations{}).CompleteLogin(context.Background(), login)

			if !errors.Is(err, ErrInvalidLogin) {
				t.Fatalf("esperava ErrInvalidLogin, recebido %v", err)
			}
			if provider.exchangedCode != "" {
				t.Fatal("o provedor não deveria ser chamado")
			}
		})
	}
}

func TestCompleteLoginRepassaAFalhaDaTroca(t *testing.T) {
	provider := &fakeProvider{exchangeError: errProviderDown}

	_, err := NewSessions(provider, &fakeAuthorizations{}).CompleteLogin(context.Background(), LoginReturn{
		Attempt: validAttempt(), State: "state-1", Code: "code-1",
	})

	if !errors.Is(err, errProviderDown) {
		t.Fatalf("esperava a falha do provedor, recebido %v", err)
	}
}

var ana = Profile{Subject: "sub-1", Email: "ana@example.com", Name: "Ana"}

func TestCurrentDevolveOPerfilComOIDTokenValido(t *testing.T) {
	provider := &fakeProvider{profiles: map[string]Profile{"id": ana}}

	current, err := NewSessions(provider, &fakeAuthorizations{}).Current(
		context.Background(), SessionTokens{IDToken: "id", RefreshToken: "refresh"})

	if err != nil || current.Profile != ana || current.Renewed != nil {
		t.Fatalf("sessão inesperada: %+v, erro %v", current, err)
	}
	if provider.refreshedWith != "" {
		t.Fatal("não deveria renovar com o ID token válido")
	}
}

func TestCurrentRenovaQuandoOIDTokenFaltaOuNaoValeMais(t *testing.T) {
	cases := map[string]SessionTokens{
		"ID token ausente": {RefreshToken: "refresh"},
		"ID token vencido": {IDToken: "vencido", RefreshToken: "refresh"},
	}
	for name, tokens := range cases {
		t.Run(name, func(t *testing.T) {
			provider := &fakeProvider{
				profiles:       map[string]Profile{"id-novo": ana},
				identifyErrors: map[string]error{"vencido": ErrUnauthenticated},
				refreshTokens:  Tokens{AccessToken: "novo", IDToken: "id-novo", ExpiresIn: time.Hour},
			}

			current, err := NewSessions(provider, &fakeAuthorizations{}).Current(context.Background(), tokens)

			if err != nil || current.Profile != ana {
				t.Fatalf("sessão inesperada: %+v, erro %v", current, err)
			}
			want := Tokens{AccessToken: "novo", IDToken: "id-novo", RefreshToken: "refresh", ExpiresIn: time.Hour}
			if current.Renewed == nil || *current.Renewed != want {
				t.Fatalf("renovação esperada %+v, recebida %+v", want, current.Renewed)
			}
		})
	}
}

func TestCurrentUsaORefreshTokenNovoQuandoOProvedorDevolve(t *testing.T) {
	provider := &fakeProvider{
		profiles:      map[string]Profile{"id-novo": ana},
		refreshTokens: Tokens{IDToken: "id-novo", RefreshToken: "refresh-2"},
	}

	current, err := NewSessions(provider, &fakeAuthorizations{}).Current(
		context.Background(), SessionTokens{RefreshToken: "refresh"})

	if err != nil || current.Renewed.RefreshToken != "refresh-2" {
		t.Fatalf("esperava o refresh token novo: %+v, erro %v", current.Renewed, err)
	}
}

func TestCurrentFalha(t *testing.T) {
	cases := map[string]struct {
		tokens   SessionTokens
		provider *fakeProvider
		want     error
	}{
		"sem tokens": {SessionTokens{}, &fakeProvider{}, ErrUnauthenticated},
		"ID token vencido e sem refresh": {
			SessionTokens{IDToken: "vencido"},
			&fakeProvider{identifyErrors: map[string]error{"vencido": ErrUnauthenticated}},
			ErrUnauthenticated,
		},
		"provedor fora do ar ao identificar": {
			SessionTokens{IDToken: "id", RefreshToken: "refresh"},
			&fakeProvider{identifyErrors: map[string]error{"id": errProviderDown}},
			errProviderDown,
		},
		"refresh recusado": {
			SessionTokens{RefreshToken: "refresh"},
			&fakeProvider{refreshError: ErrUnauthenticated},
			ErrUnauthenticated,
		},
		"renovação sem ID token válido": {
			SessionTokens{RefreshToken: "refresh"},
			&fakeProvider{
				refreshTokens:  Tokens{AccessToken: "novo"},
				identifyErrors: map[string]error{"": ErrUnauthenticated},
			},
			ErrUnauthenticated,
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := NewSessions(test.provider, &fakeAuthorizations{}).Current(context.Background(), test.tokens)

			if !errors.Is(err, test.want) {
				t.Fatalf("esperava %v, recebido %v", test.want, err)
			}
		})
	}
}

func TestCurrentNaoRenovaQuandoOProvedorEstaForaDoAr(t *testing.T) {
	provider := &fakeProvider{identifyErrors: map[string]error{"id": errProviderDown}}

	_, _ = NewSessions(provider, &fakeAuthorizations{}).Current(
		context.Background(), SessionTokens{IDToken: "id", RefreshToken: "refresh"})

	if provider.refreshedWith != "" {
		t.Fatal("falha do provedor não é sessão expirada: não deveria gastar o refresh token")
	}
}

func TestEndRevogaEDevolveOEnderecoDeSair(t *testing.T) {
	provider := &fakeProvider{logoutURL: "https://idp.example/logout"}

	end, err := NewSessions(provider, &fakeAuthorizations{}).End(context.Background(), "refresh")

	if err != nil || end.LogoutURL != "https://idp.example/logout" || end.RevokeError != nil {
		t.Fatalf("encerramento inesperado: %+v, erro %v", end, err)
	}
	if provider.revoked != "refresh" {
		t.Fatalf("deveria revogar o refresh token, revogou %q", provider.revoked)
	}
}

func TestEndSemRefreshTokenNaoChamaARevogacao(t *testing.T) {
	provider := &fakeProvider{logoutURL: "https://idp.example/logout", revokeError: errProviderDown}

	end, err := NewSessions(provider, &fakeAuthorizations{}).End(context.Background(), "")

	if err != nil || end.RevokeError != nil || provider.revoked != "" {
		t.Fatalf("não deveria revogar sem refresh token: %+v, erro %v", end, err)
	}
}

func TestEndDevolveAFalhaDaRevogacaoSemImpedirOSair(t *testing.T) {
	provider := &fakeProvider{logoutURL: "https://idp.example/logout", revokeError: errProviderDown}

	end, err := NewSessions(provider, &fakeAuthorizations{}).End(context.Background(), "refresh")

	if err != nil || end.LogoutURL == "" {
		t.Fatalf("o sair deveria seguir: %+v, erro %v", end, err)
	}
	if !errors.Is(end.RevokeError, errProviderDown) {
		t.Fatalf("esperava a falha da revogação, recebido %v", end.RevokeError)
	}
}

func TestEndFalhaSemEnderecoDeSair(t *testing.T) {
	provider := &fakeProvider{logoutError: errProviderDown, revokeError: errProviderDown}

	end, err := NewSessions(provider, &fakeAuthorizations{}).End(context.Background(), "refresh")

	if !errors.Is(err, errProviderDown) || !errors.Is(end.RevokeError, errProviderDown) {
		t.Fatalf("esperava os dois erros: %+v, erro %v", end, err)
	}
}

var legalReader = Authorization{
	PersonID:   "p-1",
	Workspaces: []WorkspaceAccess{{ID: "w-1", Name: "Jurídico", Permissions: []string{"boards:read"}}},
}

func TestCurrentDevolveAAutorizacaoDeQuemEstaLogado(t *testing.T) {
	provider := &fakeProvider{profiles: map[string]Profile{"id": ana}}
	authorizations := &fakeAuthorizations{byToken: map[string]Authorization{"access": legalReader}}

	current, err := NewSessions(provider, authorizations).Current(
		context.Background(), SessionTokens{AccessToken: "access", IDToken: "id", RefreshToken: "refresh"})

	if err != nil || current.AuthorizationError != nil || !reflect.DeepEqual(current.Authorization, legalReader) {
		t.Fatalf("autorização inesperada: %+v, erro %v", current, err)
	}
	if current.Renewed != nil {
		t.Fatal("não deveria renovar com os dois tokens válidos")
	}
}

func TestCurrentConsultaAAutorizacaoComOAccessTokenRenovado(t *testing.T) {
	provider := &fakeProvider{
		profiles:      map[string]Profile{"id-novo": ana},
		refreshTokens: Tokens{AccessToken: "novo", IDToken: "id-novo"},
	}
	authorizations := &fakeAuthorizations{byToken: map[string]Authorization{"novo": legalReader}}

	current, err := NewSessions(provider, authorizations).Current(
		context.Background(), SessionTokens{AccessToken: "velho", RefreshToken: "refresh"})

	if err != nil || !reflect.DeepEqual(current.Authorization, legalReader) {
		t.Fatalf("autorização inesperada: %+v, erro %v", current, err)
	}
	if !reflect.DeepEqual(authorizations.asked, []string{"novo"}) {
		t.Fatalf("esperava consultar só com o token renovado, consultou com %v", authorizations.asked)
	}
}

func TestCurrentRenovaUmaVezQuandoOAccessTokenNaoValeMais(t *testing.T) {
	provider := &fakeProvider{
		profiles:      map[string]Profile{"id": ana},
		refreshTokens: Tokens{AccessToken: "novo", IDToken: "id-novo"},
	}
	authorizations := &fakeAuthorizations{
		byToken: map[string]Authorization{"novo": legalReader},
		errors:  map[string]error{"vencido": ErrUnauthenticated},
	}

	current, err := NewSessions(provider, authorizations).Current(
		context.Background(), SessionTokens{AccessToken: "vencido", IDToken: "id", RefreshToken: "refresh"})

	if err != nil || !reflect.DeepEqual(current.Authorization, legalReader) {
		t.Fatalf("autorização inesperada: %+v, erro %v", current, err)
	}
	want := Tokens{AccessToken: "novo", IDToken: "id-novo", RefreshToken: "refresh"}
	if current.Renewed == nil || *current.Renewed != want {
		t.Fatalf("renovação esperada %+v, recebida %+v", want, current.Renewed)
	}
	if !reflect.DeepEqual(authorizations.asked, []string{"vencido", "novo"}) {
		t.Fatalf("esperava uma nova consulta depois de renovar, consultou com %v", authorizations.asked)
	}
}

func TestCurrentEncerraASessaoDaPessoaDesativadaSemRenovar(t *testing.T) {
	provider := &fakeProvider{profiles: map[string]Profile{"id": ana}, refreshTokens: Tokens{AccessToken: "novo"}}
	authorizations := &fakeAuthorizations{errors: map[string]error{"access": ErrPersonInactive}}

	_, err := NewSessions(provider, authorizations).Current(
		context.Background(), SessionTokens{AccessToken: "access", IDToken: "id", RefreshToken: "refresh"})

	if !errors.Is(err, ErrUnauthenticated) {
		t.Fatalf("esperava sessão não autenticada, recebido %v", err)
	}
	if provider.refreshedWith != "" || !reflect.DeepEqual(authorizations.asked, []string{"access"}) {
		t.Fatalf("pessoa desativada não renova: renovou com %q, consultas %v", provider.refreshedWith, authorizations.asked)
	}
}

func TestCurrentEncerraASessaoDaPessoaDesativadaDepoisDeRenovar(t *testing.T) {
	provider := &fakeProvider{profiles: map[string]Profile{"id": ana}, refreshTokens: Tokens{AccessToken: "novo"}}
	authorizations := &fakeAuthorizations{errors: map[string]error{"vencido": ErrUnauthenticated, "novo": ErrPersonInactive}}

	_, err := NewSessions(provider, authorizations).Current(
		context.Background(), SessionTokens{AccessToken: "vencido", IDToken: "id", RefreshToken: "refresh"})

	if !errors.Is(err, ErrUnauthenticated) {
		t.Fatalf("esperava sessão não autenticada, recebido %v", err)
	}
}

func TestCurrentEncerraASessaoQuandoOProvedorRecusaARenovacaoDoAccessToken(t *testing.T) {
	provider := &fakeProvider{profiles: map[string]Profile{"id": ana}, refreshError: ErrUnauthenticated}
	authorizations := &fakeAuthorizations{errors: map[string]error{"vencido": ErrUnauthenticated}}

	current, err := NewSessions(provider, authorizations).Current(
		context.Background(), SessionTokens{AccessToken: "vencido", IDToken: "id", RefreshToken: "refresh"})

	if !errors.Is(err, ErrUnauthenticated) {
		t.Fatalf("esperava sessão não autenticada, recebido %v", err)
	}
	if current.AuthorizationError != nil || current.Renewed != nil {
		t.Fatalf("sessão encerrada não devolve estado: %+v", current)
	}
	if provider.refreshedWith != "refresh" || !reflect.DeepEqual(authorizations.asked, []string{"vencido"}) {
		t.Fatalf("renovou com %q, consultas %v", provider.refreshedWith, authorizations.asked)
	}
}

func TestCurrentSegueLogadaSemAutorizacao(t *testing.T) {
	cases := map[string]struct {
		tokens         SessionTokens
		provider       *fakeProvider
		authorizations *fakeAuthorizations
		want           error
		wantAsked      []string
	}{
		"API de autorização fora do ar": {
			SessionTokens{AccessToken: "access", IDToken: "id", RefreshToken: "refresh"},
			&fakeProvider{profiles: map[string]Profile{"id": ana}},
			&fakeAuthorizations{errors: map[string]error{"access": errAccessDown}},
			errAccessDown,
			[]string{"access"},
		},
		"access token recusado e sem refresh token": {
			SessionTokens{AccessToken: "vencido", IDToken: "id"},
			&fakeProvider{profiles: map[string]Profile{"id": ana}},
			&fakeAuthorizations{errors: map[string]error{"vencido": ErrUnauthenticated}},
			ErrUnauthenticated,
			[]string{"vencido"},
		},
		"renovação do access token falha": {
			SessionTokens{AccessToken: "vencido", IDToken: "id", RefreshToken: "refresh"},
			&fakeProvider{profiles: map[string]Profile{"id": ana}, refreshError: errProviderDown},
			&fakeAuthorizations{errors: map[string]error{"vencido": ErrUnauthenticated}},
			errProviderDown,
			[]string{"vencido"},
		},
		"renovação do access token falha por rede e não por recusa": {
			SessionTokens{AccessToken: "vencido", IDToken: "id", RefreshToken: "refresh"},
			&fakeProvider{profiles: map[string]Profile{"id": ana}, refreshError: fmt.Errorf("chamar o provedor: %w", errProviderDown)},
			&fakeAuthorizations{errors: map[string]error{"vencido": ErrUnauthenticated}},
			errProviderDown,
			[]string{"vencido"},
		},
		"access token renovado também é recusado": {
			SessionTokens{AccessToken: "vencido", IDToken: "id", RefreshToken: "refresh"},
			&fakeProvider{profiles: map[string]Profile{"id": ana}, refreshTokens: Tokens{AccessToken: "novo"}},
			&fakeAuthorizations{errors: map[string]error{"vencido": ErrUnauthenticated, "novo": ErrUnauthenticated}},
			ErrUnauthenticated,
			[]string{"vencido", "novo"},
		},
		"tokens já renovados pelo ID token não renovam de novo": {
			SessionTokens{RefreshToken: "refresh"},
			&fakeProvider{
				profiles:      map[string]Profile{"id-novo": ana},
				refreshTokens: Tokens{AccessToken: "novo", IDToken: "id-novo"},
			},
			&fakeAuthorizations{errors: map[string]error{"novo": ErrUnauthenticated}},
			ErrUnauthenticated,
			[]string{"novo"},
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			current, err := NewSessions(test.provider, test.authorizations).Current(context.Background(), test.tokens)

			if err != nil || current.Profile != ana {
				t.Fatalf("a sessão deveria continuar válida: %+v, erro %v", current, err)
			}
			if !errors.Is(current.AuthorizationError, test.want) {
				t.Fatalf("esperava a falha %v, recebida %v", test.want, current.AuthorizationError)
			}
			if !reflect.DeepEqual(current.Authorization, Authorization{}) {
				t.Fatalf("sem resposta da API não há autorização: %+v", current.Authorization)
			}
			if !reflect.DeepEqual(test.authorizations.asked, test.wantAsked) {
				t.Fatalf("consultas esperadas %v, feitas %v", test.wantAsked, test.authorizations.asked)
			}
		})
	}
}
