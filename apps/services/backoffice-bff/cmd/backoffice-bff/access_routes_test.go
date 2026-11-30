package main

import (
	"context"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/services/backoffice-bff/internal/access"
	"apps/services/backoffice-bff/internal/core"
)

var errAccessDown = errors.New("detalhe interno do access")

type stubRelay struct {
	reply    access.Reply
	failWith map[string]error
	calls    []access.Call
	tokens   []string
}

func (s *stubRelay) Relay(_ context.Context, accessToken string, call access.Call) (access.Reply, error) {
	s.calls = append(s.calls, call)
	s.tokens = append(s.tokens, accessToken)
	if err := s.failWith[accessToken]; err != nil {
		return access.Reply{}, err
	}
	return s.reply, nil
}

func newAccessRouter(provider core.IdentityProvider, relay *stubRelay) http.Handler {
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		panic(err)
	}
	sessions := core.NewSessions(provider, &stubAuthorizations{})
	return newRouter(authHandlers{sessions: sessions, publicBaseURL: panelURL},
		accessHandlers{sessions: sessions, relay: relay}, protection)
}

func relayThrough(relay *stubRelay, provider core.IdentityProvider, request *http.Request) *http.Response {
	recorder := httptest.NewRecorder()
	newAccessRouter(provider, relay).ServeHTTP(recorder, request)
	return recorder.Result()
}

func signedIn(request *http.Request) *http.Request {
	return withCookie(withCookie(request, accessCookie, "token-da-ana"), refreshCookie, "refresh-da-ana")
}

func TestAccessRoutesRepassamAChamadaComOBearerDeQuemEstaLogado(t *testing.T) {
	relay := &stubRelay{reply: access.Reply{Status: http.StatusCreated, ContentType: "application/json", Body: []byte(`{"id":"w-9"}`)}}
	request := signedIn(httptest.NewRequest(http.MethodPost, "/access/workspaces/w-1/roles?x=1", strings.NewReader(`{"name":"Leitor"}`)))
	request.Header.Set("Origin", panelURL)

	response := relayThrough(relay, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusCreated || string(body) != `{"id":"w-9"}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if response.Header.Get("content-type") != "application/json" || response.Header.Get("Cache-Control") != "no-store" {
		t.Fatalf("cabeçalhos inesperados: %v", response.Header)
	}
	want := access.Call{Method: http.MethodPost, Path: "/workspaces/w-1/roles", Query: "x=1", Body: []byte(`{"name":"Leitor"}`)}
	if len(relay.calls) != 1 || relay.calls[0].Path != want.Path || relay.calls[0].Query != want.Query ||
		string(relay.calls[0].Body) != string(want.Body) || relay.tokens[0] != "token-da-ana" {
		t.Fatalf("chamada esperada %+v com token-da-ana, feita %+v com %v", want, relay.calls, relay.tokens)
	}
}

func TestAccessRoutesSoDeixamPassarAsRotasConhecidas(t *testing.T) {
	relay := &stubRelay{reply: access.Reply{Status: http.StatusOK}}
	cases := []string{"/access/me", "/access/../auth/session", "/access/workspaces/w-1/outra"}
	for _, path := range cases {
		t.Run(path, func(t *testing.T) {
			response := relayThrough(relay, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, path, nil)))

			if response.StatusCode == http.StatusOK || len(relay.calls) != 0 {
				t.Fatalf("rota desconhecida não deveria chegar ao access: %d, chamadas %d", response.StatusCode, len(relay.calls))
			}
		})
	}
}

func TestAccessRoutesRepassamOErroDoAccessComoVeio(t *testing.T) {
	relay := &stubRelay{reply: access.Reply{Status: http.StatusForbidden, ContentType: "application/json", Body: []byte(`{"error":{"code":"forbidden"}}`)}}

	response := relayThrough(relay, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/workspaces/w-1", nil)))

	if response.StatusCode != http.StatusForbidden || errorCode(t, response) != "forbidden" {
		t.Fatalf("esperava o 403 do access, recebido %d", response.StatusCode)
	}
}

func TestAccessRoutesRenovamOTokenVencidoEGravamOsCookies(t *testing.T) {
	relay := &stubRelay{
		reply:    access.Reply{Status: http.StatusOK, Body: []byte(`[]`)},
		failWith: map[string]error{"token-da-ana": core.ErrUnauthenticated},
	}
	provider := &stubProvider{refreshed: core.Tokens{AccessToken: "token-novo", IDToken: "id-novo", ExpiresIn: 3600e9}}

	response := relayThrough(relay, provider, signedIn(httptest.NewRequest(http.MethodGet, "/access/workspaces", nil)))

	if response.StatusCode != http.StatusOK {
		t.Fatalf("esperava 200 depois de renovar, recebido %d", response.StatusCode)
	}
	if cookie := cookieNamed(response, accessCookie); cookie == nil || cookie.Value != "token-novo" {
		t.Fatalf("esperava o cookie do token novo, recebido %+v", cookie)
	}
}

func TestAccessRoutesSemSessaoRespondem401ELimpamOsCookies(t *testing.T) {
	relay := &stubRelay{}

	response := relayThrough(relay, &stubProvider{}, httptest.NewRequest(http.MethodGet, "/access/permissions", nil))

	if response.StatusCode != http.StatusUnauthorized || errorCode(t, response) != "unauthenticated" {
		t.Fatalf("esperava 401, recebido %d", response.StatusCode)
	}
	if cookie := cookieNamed(response, refreshCookie); cookie == nil || cookie.MaxAge >= 0 {
		t.Fatalf("esperava o cookie de refresh apagado, recebido %+v", cookie)
	}
	if len(relay.calls) != 0 {
		t.Fatal("sem sessão, o access não deveria ser chamado")
	}
}

func TestAccessRoutesComOAccessForaDoArRespondem502SemVazarODetalhe(t *testing.T) {
	relay := &stubRelay{failWith: map[string]error{"token-da-ana": errAccessDown}}

	response := relayThrough(relay, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/people?query=ana", nil)))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusBadGateway || !strings.Contains(string(body), "access_unavailable") {
		t.Fatalf("esperava 502 access_unavailable, recebido %d %s", response.StatusCode, body)
	}
	if strings.Contains(string(body), errAccessDown.Error()) {
		t.Fatal("o detalhe interno não pode ir para o painel")
	}
}

func TestAccessRoutesRecusamCorpoGrandeDemais(t *testing.T) {
	relay := &stubRelay{}
	big := strings.Repeat("a", maxRequestBodyBytes+1)
	request := signedIn(httptest.NewRequest(http.MethodPost, "/access/workspaces", strings.NewReader(big)))
	request.Header.Set("Origin", panelURL)

	response := relayThrough(relay, &stubProvider{}, request)

	if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
		t.Fatalf("esperava 413, recebido %d", response.StatusCode)
	}
	if len(relay.calls) != 0 {
		t.Fatal("corpo grande demais não deveria chegar ao access")
	}
}

type failingBody struct{}

func (failingBody) Read([]byte) (int, error) { return 0, errors.New("conexão caiu") }

func TestAccessRoutesRecusamCorpoQueNaoPodeSerLido(t *testing.T) {
	relay := &stubRelay{}
	request := signedIn(httptest.NewRequest(http.MethodPost, "/access/workspaces", failingBody{}))
	request.Header.Set("Origin", panelURL)

	response := relayThrough(relay, &stubProvider{}, request)

	if response.StatusCode != http.StatusBadRequest || errorCode(t, response) != "invalid_input" {
		t.Fatalf("esperava 400, recebido %d", response.StatusCode)
	}
}

func TestAccessRoutesRecusamEscritaVindaDeOutroSite(t *testing.T) {
	relay := &stubRelay{}
	request := signedIn(httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1/members/p-1", nil))
	request.Header.Set("Sec-Fetch-Site", "cross-site")

	response := relayThrough(relay, &stubProvider{}, request)

	if response.StatusCode != http.StatusForbidden || len(relay.calls) != 0 {
		t.Fatalf("esperava 403 sem chamada ao access, recebido %d e %d chamadas", response.StatusCode, len(relay.calls))
	}
}
