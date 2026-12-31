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

func newRelayRouter(provider sessionStub, routes relayRoutesFor, service *stubRelay) http.Handler {
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		panic(err)
	}
	sessions := core.NewSessions(provider, provider, &stubAuthorizations{})
	return newRouter(authHandlers{sessions: sessions},
		protection, routes(sessions, cookies{}, service))
}

func serveThrough(routes relayRoutesFor, service *stubRelay, provider sessionStub, request *http.Request) *http.Response {
	recorder := httptest.NewRecorder()
	newRelayRouter(provider, routes, service).ServeHTTP(recorder, request)
	return recorder.Result()
}

func relayThrough(service *stubRelay, provider sessionStub, request *http.Request) *http.Response {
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

func TestAccessRoutesRepassamOPerfilDeQuemEstaLogado(t *testing.T) {
	profile := `{"id":"p-1","name":"Ana","email":"ana@example.com","platformAdmin":false,"workspaces":[]}`
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK, Header: jsonHeader(), Body: []byte(profile)}}

	response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/me", nil)))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusOK || string(body) != profile {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if len(service.calls) != 1 || service.calls[0].Method != http.MethodGet || service.calls[0].Path != "/me" ||
		service.tokens[0] != "token-da-ana" {
		t.Fatalf("esperava GET /me com token-da-ana, feita %+v com %v", service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamORenomearDoWorkspaceComOBearer(t *testing.T) {
	renamed := `{"id":"w-1","name":"Contencioso","permissions":["workspace:manage"]}`
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK, Header: jsonHeader(), Body: []byte(renamed)}}
	request := httptest.NewRequest(http.MethodPatch, "/access/workspaces/w-1", strings.NewReader(`{"name":"Contencioso"}`))
	request.Header.Set("Content-Type", "application/json")

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusOK || string(body) != renamed {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if len(service.calls) != 1 || service.calls[0].Method != http.MethodPatch || service.calls[0].Path != "/workspaces/w-1" ||
		string(service.calls[0].Body) != `{"name":"Contencioso"}` || service.tokens[0] != "token-da-ana" {
		t.Fatalf("esperava PATCH /workspaces/w-1 com token-da-ana, feita %+v com %v", service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamOConflitoDoRenomearComoVeio(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusConflict, Header: jsonHeader(), Body: []byte(`{"error":{"code":"conflict"}}`)}}
	request := httptest.NewRequest(http.MethodPatch, "/access/workspaces/w-1", strings.NewReader(`{"name":"Contencioso"}`))

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	if response.StatusCode != http.StatusConflict || errorCode(t, response) != "conflict" {
		t.Fatalf("esperava o 409 do access, recebido %d", response.StatusCode)
	}
}

func TestAccessRoutesRecusamRenomearVindoDeOutroSite(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := signedIn(httptest.NewRequest(http.MethodPatch, "/access/workspaces/w-1", strings.NewReader(`{"name":"X"}`)))
	request.Header.Set("Origin", "https://outro.example")

	response := relayThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
		t.Fatalf("esperava 403 sem chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
	}
}

func TestAccessRoutesRepassamAExclusaoDoWorkspaceComOBearer(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
	request := httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1", nil)

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("esperava 204, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 1 || service.calls[0].Method != http.MethodDelete || service.calls[0].Path != "/workspaces/w-1" ||
		service.tokens[0] != "token-da-ana" {
		t.Fatalf("esperava DELETE /workspaces/w-1 com token-da-ana, feita %+v com %v", service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamOErroDaExclusaoDoWorkspaceComoVeio(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusNotFound, Header: jsonHeader(), Body: []byte(`{"error":{"code":"not_found"}}`)}}
	request := httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1", nil)

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
		t.Fatalf("esperava o 404 do access, recebido %d", response.StatusCode)
	}
}

func TestAccessRoutesRepassamAExclusaoDoPapelComOBearer(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
	request := httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1/roles/r-1", nil)

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("esperava 204, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 1 || service.calls[0].Method != http.MethodDelete || service.calls[0].Path != "/workspaces/w-1/roles/r-1" ||
		service.tokens[0] != "token-da-ana" {
		t.Fatalf("esperava DELETE /workspaces/w-1/roles/r-1 com token-da-ana, feita %+v com %v", service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamOsErrosDaExclusaoDoPapelComoVieram(t *testing.T) {
	for _, code := range []string{"role_in_use", "last_admin_role"} {
		t.Run(code, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusConflict, Header: jsonHeader(), Body: []byte(`{"error":{"code":"` + code + `"}}`)}}
			request := httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1/roles/r-1", nil)

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			if response.StatusCode != http.StatusConflict || errorCode(t, response) != code {
				t.Fatalf("esperava o 409 %s do access, recebido %d", code, response.StatusCode)
			}
		})
	}
}

func TestAccessRoutesRecusamExcluirPapelVindoDeOutroSite(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
	request := signedIn(httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1/roles/r-1", nil))
	request.Header.Set("Origin", "https://outro.example")

	response := relayThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
		t.Fatalf("esperava 403 sem chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
	}
}

func TestAccessRoutesRecusamExcluirWorkspaceVindoDeOutroSite(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
	request := signedIn(httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1", nil))
	request.Header.Set("Origin", "https://outro.example")

	response := relayThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
		t.Fatalf("esperava 403 sem chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
	}
}

func TestAccessRoutesRepassamACriacaoDePessoaComOBearer(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusCreated, Header: jsonHeader(), Body: []byte(`{"id":"p-9"}`)}}
	request := httptest.NewRequest(http.MethodPost, "/access/people", strings.NewReader(`{"email":"ana@example.com","name":"Ana"}`))

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusCreated || string(body) != `{"id":"p-9"}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if len(service.calls) != 1 || service.calls[0].Method != http.MethodPost || service.calls[0].Path != "/people" ||
		service.tokens[0] != "token-da-ana" {
		t.Fatalf("esperava POST /people com token-da-ana, feita %+v com %v", service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamOsErrosDaCriacaoDePessoaComoVieram(t *testing.T) {
	cases := map[string]int{"identity_exists": http.StatusConflict, "identity_unavailable": http.StatusServiceUnavailable}
	for code, status := range cases {
		t.Run(code, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: status, Header: jsonHeader(), Body: []byte(`{"error":{"code":"` + code + `"}}`)}}
			request := httptest.NewRequest(http.MethodPost, "/access/people", strings.NewReader(`{"email":"ana@example.com","name":"Ana"}`))

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			if response.StatusCode != status || errorCode(t, response) != code {
				t.Fatalf("esperava %d %s do access, recebido %d", status, code, response.StatusCode)
			}
		})
	}
}

func TestAccessRoutesRepassamAListaDeAdministradoresDaPlataforma(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK, Header: jsonHeader(), Body: []byte(`{"items":[]}`)}}

	response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/platform-admins", nil)))

	if response.StatusCode != http.StatusOK {
		t.Fatalf("esperava 200, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 1 || service.calls[0].Method != http.MethodGet || service.calls[0].Path != "/platform-admins" ||
		service.tokens[0] != "token-da-ana" {
		t.Fatalf("esperava GET /platform-admins com token-da-ana, feita %+v com %v", service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamAConcessaoEARetiradaDaAdministracaoDaPlataforma(t *testing.T) {
	for _, method := range []string{http.MethodPut, http.MethodDelete} {
		t.Run(method, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
			request := httptest.NewRequest(method, "/access/platform-admins/p-1", nil)

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			if response.StatusCode != http.StatusNoContent {
				t.Fatalf("esperava 204, recebido %d", response.StatusCode)
			}
			if len(service.calls) != 1 || service.calls[0].Method != method || service.calls[0].Path != "/platform-admins/p-1" ||
				service.tokens[0] != "token-da-ana" {
				t.Fatalf("esperava %s /platform-admins/p-1 com token-da-ana, feita %+v com %v", method, service.calls, service.tokens)
			}
		})
	}
}

func TestAccessRoutesRepassamADesativacaoEAReativacaoDaPessoa(t *testing.T) {
	for _, action := range []string{"deactivation", "reactivation"} {
		t.Run(action, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
			request := httptest.NewRequest(http.MethodPost, "/access/people/p-1/"+action, nil)

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			if response.StatusCode != http.StatusNoContent {
				t.Fatalf("esperava 204, recebido %d", response.StatusCode)
			}
			if len(service.calls) != 1 || service.calls[0].Method != http.MethodPost || service.calls[0].Path != "/people/p-1/"+action ||
				service.tokens[0] != "token-da-ana" {
				t.Fatalf("esperava POST /people/p-1/%s com token-da-ana, feita %+v com %v", action, service.calls, service.tokens)
			}
		})
	}
}

func TestAccessRoutesRepassamOsErrosDaDesativacaoComoVieram(t *testing.T) {
	cases := map[string]int{
		"already_inactive":     http.StatusConflict,
		"last_platform_admin":  http.StatusConflict,
		"identity_unavailable": http.StatusServiceUnavailable,
		"person_inactive":      http.StatusForbidden,
	}
	for code, status := range cases {
		t.Run(code, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: status, Header: jsonHeader(), Body: []byte(`{"error":{"code":"` + code + `"}}`)}}
			request := httptest.NewRequest(http.MethodPost, "/access/people/p-1/deactivation", nil)

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			if response.StatusCode != status || errorCode(t, response) != code {
				t.Fatalf("esperava %d %s do access, recebido %d", status, code, response.StatusCode)
			}
		})
	}
}

func TestAccessRoutesRepassamOErroDoUltimoAdministradorDaPlataformaComoVeio(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusConflict, Header: jsonHeader(), Body: []byte(`{"error":{"code":"last_platform_admin"}}`)}}
	request := httptest.NewRequest(http.MethodDelete, "/access/platform-admins/p-1", nil)

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	if response.StatusCode != http.StatusConflict || errorCode(t, response) != "last_platform_admin" {
		t.Fatalf("esperava o 409 last_platform_admin do access, recebido %d", response.StatusCode)
	}
}

func TestAccessRoutesRecusamAdministrarPessoasVindoDeOutroSite(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodPost, "/access/people"},
		{http.MethodPost, "/access/people/p-1/deactivation"},
		{http.MethodPost, "/access/people/p-1/reactivation"},
		{http.MethodPut, "/access/platform-admins/p-1"},
		{http.MethodDelete, "/access/platform-admins/p-1"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
			request := signedIn(httptest.NewRequest(test.method, test.path, nil))
			request.Header.Set("Origin", "https://outro.example")

			response := relayThrough(service, &stubProvider{}, request)

			if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
				t.Fatalf("esperava 403 sem chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
			}
		})
	}
}

func TestAccessRoutesSoDeixamPassarAsRotasConhecidas(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	cases := []string{"/access/desconhecida", "/access/../auth/session", "/access/workspaces/w-1/outra"}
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

	response := relayThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/access/desconhecida", nil)))

	if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
		t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 0 {
		t.Fatal("rota fora da lista não deveria chegar ao access")
	}
}

func TestAccessRoutesLevamOEspacoNaLinhaDoPedidoSemMudarOCaminhoDoAccess(t *testing.T) {
	for _, pattern := range accessRoutePatterns {
		if !strings.Contains(pattern, accessPrefix+"/workspaces/") {
			continue
		}
		t.Run(pattern, func(t *testing.T) {
			output := captureLogs(t, "info")
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			relayThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(method, path, strings.NewReader(`{}`))))

			summary := requestSummary(t, output)
			if summary["route"] != pattern || summary["workspaceId"] != "workspaceId-1" {
				t.Fatalf("a linha do pedido deveria levar a rota e o espaço: %v", summary)
			}
			if len(service.calls) != 1 || service.calls[0].Path != strings.TrimPrefix(path, accessPrefix) {
				t.Fatalf("esperava uma chamada ao access em %s, feitas %+v", path, service.calls)
			}
		})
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

func TestAccessRoutesEntregamAoRepasseARevisaoLidaEADevolvemNaResposta(t *testing.T) {
	cases := []struct {
		method string
		path   string
	}{
		{http.MethodPatch, "/access/workspaces/w-1"},
		{http.MethodDelete, "/access/workspaces/w-1"},
		{http.MethodPut, "/access/workspaces/w-1/roles/r-1"},
		{http.MethodDelete, "/access/workspaces/w-1/groups/g-1"},
		{http.MethodPut, "/access/workspaces/w-1/members/p-1"},
		{http.MethodPut, "/access/workspaces/w-1/members/p-1/attributes"},
	}
	for _, testCase := range cases {
		header := jsonHeader()
		header.Set("ETag", `"4"`)
		service := &stubRelay{reply: relay.Reply{Status: http.StatusPreconditionFailed, Header: header, Body: []byte(`{}`)}}
		request := httptest.NewRequest(testCase.method, testCase.path, strings.NewReader(`{}`))
		request.Header.Set("Content-Type", "application/json")
		request.Header.Set("If-Match", `"3"`)

		response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

		if len(service.calls) != 1 || service.calls[0].Header.Get("If-Match") != `"3"` {
			t.Fatalf("%s %s: o If-Match deveria seguir para o access: %+v", testCase.method, testCase.path, service.calls)
		}
		if response.StatusCode != http.StatusPreconditionFailed || response.Header.Get("ETag") != `"4"` {
			t.Fatalf("%s %s: esperava o 412 e o ETag do access: %d %v", testCase.method, testCase.path, response.StatusCode, response.Header)
		}
	}
}
