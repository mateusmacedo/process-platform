package main

import (
	"context"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

var errAccessDown = errors.New("detalhe interno do access")

func jsonHeader() http.Header {
	return http.Header{"Content-Type": {"application/json"}}
}

type stubRelay struct {
	reply    relay.Reply
	failWith map[string]error
	calls    []relay.Call
	tokens   []string
}

func (s *stubRelay) Relay(_ context.Context, accessToken string, call relay.Call) (relay.Reply, error) {
	s.calls = append(s.calls, call)
	s.tokens = append(s.tokens, accessToken)
	if err := s.failWith[accessToken]; err != nil {
		return relay.Reply{}, err
	}
	return s.reply, nil
}

type relayRoutesFor func(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes

func newRelayRouter(provider core.IdentityProvider, routes relayRoutesFor, service *stubRelay) http.Handler {
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		panic(err)
	}
	sessions := core.NewSessions(provider, &stubAuthorizations{})
	return newRouter(authHandlers{sessions: sessions, publicBaseURL: panelURL},
		protection, routes(sessions, cookies{}, service))
}

func serveThrough(routes relayRoutesFor, service *stubRelay, provider core.IdentityProvider, request *http.Request) *http.Response {
	recorder := httptest.NewRecorder()
	newRelayRouter(provider, routes, service).ServeHTTP(recorder, request)
	return recorder.Result()
}

func relayThrough(service *stubRelay, provider core.IdentityProvider, request *http.Request) *http.Response {
	return serveThrough(accessRelay, service, provider, request)
}

func signedIn(request *http.Request) *http.Request {
	return withCookie(withCookie(request, accessCookie, "token-da-ana"), refreshCookie, "refresh-da-ana")
}

func writingFromPanel(request *http.Request) *http.Request {
	request.Header.Set("Origin", panelURL)
	return signedIn(request)
}

func TestAccessRoutesRepassamAChamadaComOBearerDeQuemEstaLogado(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusCreated, Header: jsonHeader(), Body: []byte(`{"id":"w-9"}`)}}
	request := signedIn(httptest.NewRequest(http.MethodPost, "/access/workspaces/w-1/roles?x=1", strings.NewReader(`{"name":"Leitor"}`)))
	request.Header.Set("Origin", panelURL)

	response := relayThrough(service, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusCreated || string(body) != `{"id":"w-9"}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if response.Header.Get("content-type") != "application/json" || response.Header.Get("Cache-Control") != "no-store" {
		t.Fatalf("cabeçalhos inesperados: %v", response.Header)
	}
	want := relay.Call{Method: http.MethodPost, Path: "/workspaces/w-1/roles", Query: "x=1", Body: []byte(`{"name":"Leitor"}`)}
	if len(service.calls) != 1 || service.calls[0].Path != want.Path || service.calls[0].Query != want.Query ||
		string(service.calls[0].Body) != string(want.Body) || service.tokens[0] != "token-da-ana" {
		t.Fatalf("chamada esperada %+v com token-da-ana, feita %+v com %v", want, service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamOCursorDaListaDeWorkspaces(t *testing.T) {
	page := `{"items":[{"id":"w-21","name":"Vendas","permissions":[]}]}`
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK, Header: jsonHeader(), Body: []byte(page)}}

	response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/workspaces?cursor=abc%3D", nil)))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusOK || string(body) != page {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if len(service.calls) != 1 || service.calls[0].Path != "/workspaces" || service.calls[0].Query != "cursor=abc%3D" {
		t.Fatalf("esperava GET /workspaces?cursor=abc%%3D, feita %+v", service.calls)
	}
}

func TestAccessRoutesSoDeixamPassarAsRotasConhecidas(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	cases := []string{"/access/me", "/access/../auth/session", "/access/workspaces/w-1/outra"}
	for _, path := range cases {
		t.Run(path, func(t *testing.T) {
			response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, path, nil)))

			if response.StatusCode == http.StatusOK || len(service.calls) != 0 {
				t.Fatalf("rota desconhecida não deveria chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
			}
		})
	}
}

func TestAccessRoutesRespondem404ForaDaListaNoCorpoDeErroDoBFF(t *testing.T) {
	service := &stubRelay{}

	response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/me", nil)))

	if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
		t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 0 {
		t.Fatal("rota fora da lista não deveria chegar ao access")
	}
}

func TestAccessRoutesRepassamOErroDoAccessComoVeio(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusForbidden, Header: jsonHeader(), Body: []byte(`{"error":{"code":"forbidden"}}`)}}

	response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/workspaces/w-1", nil)))

	if response.StatusCode != http.StatusForbidden || errorCode(t, response) != "forbidden" {
		t.Fatalf("esperava o 403 do access, recebido %d", response.StatusCode)
	}
}

func TestAccessRoutesRenovamOTokenVencidoEGravamOsCookies(t *testing.T) {
	service := &stubRelay{
		reply:    relay.Reply{Status: http.StatusOK, Body: []byte(`[]`)},
		failWith: map[string]error{"token-da-ana": core.ErrUnauthenticated},
	}
	provider := &stubProvider{refreshed: core.Tokens{AccessToken: "token-novo", IDToken: "id-novo", ExpiresIn: 3600e9}}

	response := relayThrough(service, provider, signedIn(httptest.NewRequest(http.MethodGet, "/access/workspaces", nil)))

	if response.StatusCode != http.StatusOK {
		t.Fatalf("esperava 200 depois de renovar, recebido %d", response.StatusCode)
	}
	if cookie := cookieNamed(response, accessCookie); cookie == nil || cookie.Value != "token-novo" {
		t.Fatalf("esperava o cookie do token novo, recebido %+v", cookie)
	}
}

func TestAccessRoutesSemSessaoRespondem401ELimpamOsCookies(t *testing.T) {
	service := &stubRelay{}

	response := relayThrough(service, &stubProvider{}, httptest.NewRequest(http.MethodGet, "/access/permissions", nil))

	if response.StatusCode != http.StatusUnauthorized || errorCode(t, response) != "unauthenticated" {
		t.Fatalf("esperava 401, recebido %d", response.StatusCode)
	}
	if cookie := cookieNamed(response, refreshCookie); cookie == nil || cookie.MaxAge >= 0 {
		t.Fatalf("esperava o cookie de refresh apagado, recebido %+v", cookie)
	}
	if len(service.calls) != 0 {
		t.Fatal("sem sessão, o access não deveria ser chamado")
	}
}

func TestAccessRoutesComOAccessForaDoArRespondem502SemVazarODetalhe(t *testing.T) {
	service := &stubRelay{failWith: map[string]error{"token-da-ana": errAccessDown}}

	response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/people?query=ana", nil)))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusBadGateway || !strings.Contains(string(body), "access_unavailable") {
		t.Fatalf("esperava 502 access_unavailable, recebido %d %s", response.StatusCode, body)
	}
	if strings.Contains(string(body), errAccessDown.Error()) {
		t.Fatal("o detalhe interno não pode ir para o painel")
	}
}

func TestAccessRoutesRecusamCorpoGrandeDemais(t *testing.T) {
	service := &stubRelay{}
	big := strings.Repeat("a", accessMaxRequestBytes+1)
	request := signedIn(httptest.NewRequest(http.MethodPost, "/access/workspaces", strings.NewReader(big)))
	request.Header.Set("Origin", panelURL)

	response := relayThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
		t.Fatalf("esperava 413, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 0 {
		t.Fatal("corpo grande demais não deveria chegar ao access")
	}
}

type failingBody struct{}

func (failingBody) Read([]byte) (int, error) { return 0, errors.New("conexão caiu") }

func TestAccessRoutesRecusamCorpoQueNaoPodeSerLido(t *testing.T) {
	service := &stubRelay{}
	request := signedIn(httptest.NewRequest(http.MethodPost, "/access/workspaces", failingBody{}))
	request.Header.Set("Origin", panelURL)

	response := relayThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusBadRequest || errorCode(t, response) != "invalid_input" {
		t.Fatalf("esperava 400, recebido %d", response.StatusCode)
	}
}

func TestAccessRoutesRecusamEscritaVindaDeOutroSite(t *testing.T) {
	service := &stubRelay{}
	request := signedIn(httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1/members/p-1", nil))
	request.Header.Set("Sec-Fetch-Site", "cross-site")

	response := relayThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
		t.Fatalf("esperava 403 sem chamada ao access, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
	}
}
