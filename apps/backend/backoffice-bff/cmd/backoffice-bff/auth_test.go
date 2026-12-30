package main

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

const panelURL = "http://localhost:3000"

var (
	ana             = core.Profile{Subject: "sub-1", Email: "ana@example.com", Name: "Ana"}
	errProviderDown = errors.New("detalhe interno do provedor")
)

type stubProvider struct {
	profile       core.Profile
	identifyError error

	refreshed    core.Tokens
	refreshError error

	revoked     string
	revokeError error
}

// sessionStub cumpre as duas portas da sessão.
type sessionStub interface {
	core.SessionRenewer
	core.IdentityVerifier
}

func (s *stubProvider) Refresh(context.Context, string) (core.Tokens, error) {
	return s.refreshed, s.refreshError
}

func (s *stubProvider) Identify(context.Context, string) (core.Profile, error) {
	return s.profile, s.identifyError
}

func (s *stubProvider) Revoke(_ context.Context, refreshToken string) error {
	s.revoked = refreshToken
	return s.revokeError
}

type stubAuthorizations struct {
	authorization core.Authorization
	err           error
	askedWith     string
}

func (s *stubAuthorizations) Of(_ context.Context, accessToken string) (core.Authorization, error) {
	s.askedWith = accessToken
	return s.authorization, s.err
}

func newTestRouter(provider sessionStub) http.Handler {
	return newAuthorizedRouter(provider, &stubAuthorizations{})
}

func newAuthorizedRouter(provider sessionStub, authorizations core.Authorizations) http.Handler {
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		panic(err)
	}
	sessions := core.NewSessions(provider, provider, authorizations)
	handlers := authHandlers{sessions: sessions, cookies: cookies{secure: false}}
	return newRouter(handlers, protection, accessRelay(sessions, cookies{}, &stubRelay{}))
}

func respond(t *testing.T, provider sessionStub, request *http.Request) *http.Response {
	t.Helper()
	recorder := httptest.NewRecorder()
	newTestRouter(provider).ServeHTTP(recorder, request)
	return recorder.Result()
}

func cookieNamed(response *http.Response, name string) *http.Cookie {
	for _, cookie := range response.Cookies() {
		if cookie.Name == name {
			return cookie
		}
	}
	return nil
}

func errorCode(t *testing.T, response *http.Response) string {
	t.Helper()
	var body errorResponse
	if err := json.NewDecoder(response.Body).Decode(&body); err != nil {
		t.Fatalf("corpo de erro não é JSON válido: %v", err)
	}
	return body.Error.Code
}

func withCookie(request *http.Request, name, value string) *http.Request {
	request.AddCookie(&http.Cookie{Name: name, Value: value})
	return request
}

func TestSessionUsaOEmailQuandoOProvedorNaoTemONome(t *testing.T) {
	provider := &stubProvider{profile: core.Profile{Subject: "sub-2", Email: "bia@example.com"}}
	request := withCookie(httptest.NewRequest(http.MethodGet, "/auth/session", nil), idCookie, "id")

	response := respond(t, provider, request)

	var body sessionResponse
	_ = json.NewDecoder(response.Body).Decode(&body)
	if body.User.DisplayName != "bia@example.com" {
		t.Fatalf("nome exibido inesperado: %+v", body.User)
	}
	if strings.Contains(response.Header.Get("set-cookie"), idCookie) {
		t.Fatal("sem renovação, os cookies não mudam")
	}
}

func sessionRequest() *http.Request {
	request := httptest.NewRequest(http.MethodGet, "/auth/session", nil)
	return withCookie(withCookie(request, idCookie, "id"), accessCookie, "access")
}

func TestSessionDevolveAAutorizacaoQueOAccessInforma(t *testing.T) {
	authorizations := &stubAuthorizations{authorization: core.Authorization{
		PersonID:      "p-1",
		PlatformAdmin: true,
		Workspaces: []core.WorkspaceAccess{
			{ID: "w-1", Name: "Jurídico", Permissions: []string{"boards:read"}},
		},
	}}
	recorder := httptest.NewRecorder()

	newAuthorizedRouter(&stubProvider{profile: ana}, authorizations).ServeHTTP(recorder, sessionRequest())

	want := `{"user":{"displayName":"Ana","email":"ana@example.com","personId":"p-1"},"platformAdmin":true,` +
		`"workspaces":[{"id":"w-1","name":"Jurídico","permissions":["boards:read"]}],"recentWorkspaceIds":[]}`
	if got := strings.TrimSpace(recorder.Body.String()); got != want {
		t.Fatalf("corpo esperado %s, recebido %s", want, got)
	}
	if authorizations.askedWith != "access" {
		t.Fatalf("deveria consultar com o access token do cookie, consultou com %q", authorizations.askedWith)
	}
}

func TestSessionNuncaDevolveListaNula(t *testing.T) {
	cases := map[string]struct {
		authorization core.Authorization
		want          string
	}{
		"sem workspaces":           {core.Authorization{}, `"workspaces":[]`},
		"workspace sem permissões": {core.Authorization{Workspaces: []core.WorkspaceAccess{{ID: "w-1"}}}, `"permissions":[]`},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			recorder := httptest.NewRecorder()

			newAuthorizedRouter(&stubProvider{profile: ana}, &stubAuthorizations{authorization: test.authorization}).
				ServeHTTP(recorder, sessionRequest())

			if !strings.Contains(recorder.Body.String(), test.want) {
				t.Fatalf("esperava %s no corpo: %s", test.want, recorder.Body.String())
			}
		})
	}
}

func TestSessionComOAccessForaDoArResponde502SemEncerrarASessao(t *testing.T) {
	logs := captureLogs(t, "info")
	recorder := httptest.NewRecorder()

	newAuthorizedRouter(&stubProvider{profile: ana}, &stubAuthorizations{err: errors.New("detalhe interno do access")}).
		ServeHTTP(recorder, sessionRequest())

	if recorder.Code != http.StatusBadGateway {
		t.Fatalf("status esperado 502, recebido %d", recorder.Code)
	}
	body := recorder.Body.String()
	if !strings.Contains(body, `"code":"authorization_unavailable"`) {
		t.Fatalf("esperava o código authorization_unavailable: %s", body)
	}
	if strings.Contains(body, `"workspaces"`) {
		t.Fatalf("a resposta não pode parecer a de quem não tem workspace: %s", body)
	}
	if strings.Contains(body, "detalhe interno") {
		t.Fatalf("a resposta vazou o detalhe do access: %s", body)
	}
	if cookieNamed(recorder.Result(), idCookie) != nil {
		t.Fatal("falha do access não encerra a sessão")
	}
	if !strings.Contains(logs.String(), "authorization_lookup_failed") {
		t.Fatalf("a falha deveria ir para o log: %s", logs.String())
	}
}

func TestSessionComOAccessForaDoArGravaOsCookiesRenovados(t *testing.T) {
	captureLogs(t, "info")
	provider := &stubProvider{profile: ana, refreshed: core.Tokens{AccessToken: "novo", IDToken: "id-novo", ExpiresIn: time.Hour}}
	request := withCookie(httptest.NewRequest(http.MethodGet, "/auth/session", nil), refreshCookie, "refresh")
	recorder := httptest.NewRecorder()

	newAuthorizedRouter(provider, &stubAuthorizations{err: errors.New("access fora do ar")}).ServeHTTP(recorder, request)

	if recorder.Code != http.StatusBadGateway {
		t.Fatalf("status esperado 502, recebido %d", recorder.Code)
	}
	if renewed := cookieNamed(recorder.Result(), accessCookie); renewed == nil || renewed.Value != "novo" {
		t.Fatalf("esperava o cookie do access token renovado, recebido %+v", renewed)
	}
}

func TestSessionSemSessaoResponde401ELimpaOsCookies(t *testing.T) {
	response := respond(t, &stubProvider{}, httptest.NewRequest(http.MethodGet, "/auth/session", nil))

	if response.StatusCode != http.StatusUnauthorized {
		t.Fatalf("status esperado 401, recebido %d", response.StatusCode)
	}
	if cleared := cookieNamed(response, idCookie); cleared == nil || cleared.MaxAge >= 0 {
		t.Fatalf("o cookie do ID token deveria ser apagado: %+v", cleared)
	}
	if code := errorCode(t, response); code != "unauthenticated" {
		t.Fatalf("código de erro inesperado: %s", code)
	}
}

func TestSessionComRefreshTokenRecusadoPeloProvedorResponde401ELimpaOsCookies(t *testing.T) {
	provider := &stubProvider{refreshError: core.ErrUnauthenticated}
	request := withCookie(httptest.NewRequest(http.MethodGet, "/auth/session", nil), refreshCookie, "refresh-de-pessoa-desativada")

	response := respond(t, provider, request)

	if response.StatusCode != http.StatusUnauthorized {
		t.Fatalf("status esperado 401, recebido %d", response.StatusCode)
	}
	for _, name := range []string{idCookie, accessCookie, refreshCookie} {
		if cleared := cookieNamed(response, name); cleared == nil || cleared.MaxAge >= 0 {
			t.Fatalf("o cookie %s deveria ser apagado: %+v", name, cleared)
		}
	}
	if code := errorCode(t, response); code != "unauthenticated" {
		t.Fatalf("código de erro inesperado: %s", code)
	}
}

func TestSessionComRenovacaoDoAccessRecusadaPeloProvedorResponde401ELimpaOsCookies(t *testing.T) {
	captureLogs(t, "info")
	request := withCookie(sessionRequest(), refreshCookie, "refresh-de-pessoa-desativada")
	recorder := httptest.NewRecorder()

	newAuthorizedRouter(&stubProvider{profile: ana, refreshError: core.ErrUnauthenticated}, &stubAuthorizations{err: core.ErrUnauthenticated}).
		ServeHTTP(recorder, request)

	response := recorder.Result()
	if response.StatusCode != http.StatusUnauthorized {
		t.Fatalf("status esperado 401, recebido %d", response.StatusCode)
	}
	for _, name := range []string{idCookie, accessCookie, refreshCookie} {
		if cleared := cookieNamed(response, name); cleared == nil || cleared.MaxAge >= 0 {
			t.Fatalf("o cookie %s deveria ser apagado: %+v", name, cleared)
		}
	}
	if code := errorCode(t, response); code != "unauthenticated" {
		t.Fatalf("código de erro inesperado: %s", code)
	}
}

func TestSessionComFalhaDeRedeNaRenovacaoDoAccessResponde502SemEncerrarASessao(t *testing.T) {
	captureLogs(t, "info")
	request := withCookie(sessionRequest(), refreshCookie, "refresh")
	recorder := httptest.NewRecorder()

	newAuthorizedRouter(&stubProvider{profile: ana, refreshError: errors.New("rede fora do ar")}, &stubAuthorizations{err: core.ErrUnauthenticated}).
		ServeHTTP(recorder, request)

	if recorder.Code != http.StatusBadGateway {
		t.Fatalf("status esperado 502, recebido %d", recorder.Code)
	}
	if cookieNamed(recorder.Result(), refreshCookie) != nil {
		t.Fatal("falha de rede não encerra a sessão")
	}
}

func TestSessionDePessoaDesativadaResponde401ELimpaOsCookies(t *testing.T) {
	recorder := httptest.NewRecorder()

	newAuthorizedRouter(&stubProvider{profile: ana}, &stubAuthorizations{err: core.ErrPersonInactive}).
		ServeHTTP(recorder, sessionRequest())

	response := recorder.Result()
	if response.StatusCode != http.StatusUnauthorized {
		t.Fatalf("status esperado 401, recebido %d", response.StatusCode)
	}
	for _, name := range []string{idCookie, accessCookie, refreshCookie} {
		if cleared := cookieNamed(response, name); cleared == nil || cleared.MaxAge >= 0 {
			t.Fatalf("o cookie %s deveria ser apagado: %+v", name, cleared)
		}
	}
	if code := errorCode(t, response); code != "unauthenticated" {
		t.Fatalf("código de erro inesperado: %s", code)
	}
}

func TestSessionComProvedorForaDoArResponde502SemVazarODetalhe(t *testing.T) {
	captureLogs(t, "info")
	request := withCookie(httptest.NewRequest(http.MethodGet, "/auth/session", nil), idCookie, "id")

	recorder := httptest.NewRecorder()
	newTestRouter(&stubProvider{identifyError: errProviderDown}).ServeHTTP(recorder, request)

	if recorder.Code != http.StatusBadGateway {
		t.Fatalf("status esperado 502, recebido %d", recorder.Code)
	}
	if strings.Contains(recorder.Body.String(), "detalhe interno") {
		t.Fatalf("a resposta vazou o detalhe do provedor: %s", recorder.Body.String())
	}
	if cookieNamed(recorder.Result(), idCookie) != nil {
		t.Fatal("falha do provedor não encerra a sessão")
	}
}

func logoutRequest(headers map[string]string) *http.Request {
	request := httptest.NewRequest(http.MethodPost, "/auth/logout", nil)
	for name, value := range headers {
		request.Header.Set(name, value)
	}
	return withCookie(request, refreshCookie, "refresh")
}

var fromPanel = map[string]string{"sec-fetch-site": "same-origin"}

func TestLogoutRevogaELimpaOsCookiesSemCorpo(t *testing.T) {
	provider := &stubProvider{}

	response := respond(t, provider, logoutRequest(fromPanel))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("status esperado 204, recebido %d", response.StatusCode)
	}
	body, _ := io.ReadAll(response.Body)
	if len(body) != 0 {
		t.Fatalf("o sair não tem corpo: %s", body)
	}
	if provider.revoked != "refresh" {
		t.Fatalf("deveria revogar o refresh token, revogou %q", provider.revoked)
	}
	assertSessionCleared(t, response)
}

func assertSessionCleared(t *testing.T, response *http.Response) {
	t.Helper()
	for _, name := range []string{accessCookie, idCookie, refreshCookie} {
		if cleared := cookieNamed(response, name); cleared == nil || cleared.MaxAge >= 0 {
			t.Fatalf("o cookie %s deveria ser apagado: %+v", name, cleared)
		}
	}
}

func TestLogoutRecusaRequisicaoVindaDeOutroSite(t *testing.T) {
	cases := map[string]map[string]string{
		"navegador diz que é de outro site": {"sec-fetch-site": "cross-site"},
		"origem de outro site":              {"origin": "https://evil.example"},
		"origem parecida com a do painel":   {"origin": panelURL + ".evil.example"},
	}
	for name, headers := range cases {
		t.Run(name, func(t *testing.T) {
			provider := &stubProvider{}

			response := respond(t, provider, logoutRequest(headers))

			if response.StatusCode != http.StatusForbidden || provider.revoked != "" {
				t.Fatalf("a requisição deveria ser recusada: %d", response.StatusCode)
			}
			if cookieNamed(response, idCookie) != nil {
				t.Fatal("outro site não pode encerrar a sessão")
			}
			if code := errorCode(t, response); code != "forbidden" {
				t.Fatalf("código de erro inesperado: %s", code)
			}
		})
	}
}

func TestLogoutAceitaAOrigemDoPainelAtrasDoBalanceador(t *testing.T) {
	provider := &stubProvider{}

	response := respond(t, provider, logoutRequest(map[string]string{"origin": panelURL}))

	if response.StatusCode != http.StatusNoContent || provider.revoked != "refresh" {
		t.Fatalf("a origem do painel deveria ser aceita: %d", response.StatusCode)
	}
}

func TestCrossOriginProtectionRecusaOrigemDoPainelInvalida(t *testing.T) {
	if _, err := crossOriginProtection("painel sem esquema"); err == nil {
		t.Fatal("esperava erro")
	}
}

func TestLogoutEncerraASessaoLocalMesmoComOProvedorForaDoAr(t *testing.T) {
	logs := captureLogs(t, "info")
	provider := &stubProvider{revokeError: errProviderDown}

	response := respond(t, provider, logoutRequest(fromPanel))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("status esperado 204, recebido %d", response.StatusCode)
	}
	assertSessionCleared(t, response)
	if !strings.Contains(logs.String(), "refresh_token_revoke_failed") {
		t.Fatalf("a falha deveria ir para o log: %s", logs.String())
	}
}

// rejectingOwners recusa o access token, para o canal tentar renovar a sessão.
func rejectingOwners() realtimeOwners {
	owners := newRealtimeOwners()
	owners.board.failWith(failingAlways(core.ErrUnauthenticated))
	return owners
}

func TestRenovacaoRecusadaGeraUmaLinhaInfoEQuemChegaSemCookieNao(t *testing.T) {
	refused := &stubProvider{refreshError: core.ErrUnauthenticated}
	withRefresh := func(request *http.Request) *http.Request { return withCookie(request, refreshCookie, "refresh") }
	cases := map[string]struct {
		router  http.Handler
		request *http.Request
		lines   int
	}{
		"sessão":     {newTestRouter(refused), withRefresh(httptest.NewRequest(http.MethodGet, "/auth/session", nil)), 1},
		"repasse":    {newTestRouter(refused), withRefresh(httptest.NewRequest(http.MethodGet, "/access/workspaces", nil)), 1},
		"tempo real": {realtimeRouter(refused, rejectingOwners()), streamRequest(boardStream), 1},
		"sem cookie": {newTestRouter(refused), httptest.NewRequest(http.MethodGet, "/auth/session", nil), 0},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			logs := captureLogs(t, "info")
			recorder := httptest.NewRecorder()

			test.router.ServeHTTP(recorder, test.request)

			if recorder.Code != http.StatusUnauthorized {
				t.Fatalf("status esperado 401, recebido %d: %s", recorder.Code, recorder.Body)
			}
			if got := strings.Count(logs.String(), `"session_renewal_refused"`); got != test.lines {
				t.Fatalf("esperava %d linha, vieram %d: %s", test.lines, got, logs)
			}
			if test.lines > 0 && !strings.Contains(logs.String(), `"level":"info","message":"session_renewal_refused"`) {
				t.Fatalf("a recusa da renovação é INFO: %s", logs)
			}
		})
	}
}

func TestCookiesSegurosUsamOPrefixoHost(t *testing.T) {
	recorder := httptest.NewRecorder()
	secure := cookies{secure: true}

	secure.setSession(recorder, core.Tokens{AccessToken: "access", IDToken: "id", ExpiresIn: time.Minute})

	issued := recorder.Result().Cookies()
	if len(issued) != 2 || issued[1].Name != "__Host-"+idCookie || !issued[1].Secure || issued[1].Path != "/" {
		t.Fatalf("cookie seguro inesperado: %+v", issued)
	}
	request := httptest.NewRequest(http.MethodGet, "/", nil)
	request.AddCookie(issued[1])
	if secure.sessionTokens(request).IDToken != "id" {
		t.Fatal("o cookie seguro deveria ser lido pelo mesmo nome")
	}
}
