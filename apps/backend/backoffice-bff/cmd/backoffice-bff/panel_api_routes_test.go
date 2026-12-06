package main

import (
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

func panelAPIThrough(service *stubRelay, provider core.IdentityProvider, request *http.Request) *http.Response {
	return serveThrough(panelAPIRelay, service, provider, request)
}

func writingFromPanel(request *http.Request) *http.Request {
	request.Header.Set("Origin", panelURL)
	return signedIn(request)
}

func TestPanelAPIRoutesLevamAsRotasDoContratoSemOPrefixo(t *testing.T) {
	cases := []struct{ method, path, want string }{
		{http.MethodGet, "/panel-api/process-definitions", "/process-definitions"},
		{http.MethodPost, "/panel-api/process-definitions", "/process-definitions"},
		{http.MethodGet, "/panel-api/process-definitions/process-1", "/process-definitions/process-1"},
		{http.MethodPut, "/panel-api/process-definitions/process-1", "/process-definitions/process-1"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := panelAPIThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
				t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
			}
			if service.calls[0].Method != test.method || service.calls[0].Path != test.want || service.tokens[0] != "token-da-ana" {
				t.Fatalf("chamada inesperada: %+v com %v", service.calls[0], service.tokens)
			}
		})
	}
}

func TestPanelAPIRoutesSoDeixamPassarAsRotasDoContrato(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/health"},
		{http.MethodGet, "/panel-api/mockoon-admin/environment"},
		{http.MethodPost, "/panel-api/mockoon-admin/state/purge"},
		{http.MethodGet, "/mockoon-admin/environment"},
		{http.MethodGet, "/panel-api/boards"},
		{http.MethodPost, "/panel-api/boards"},
		{http.MethodGet, "/panel-api/boards/board-1"},
		{http.MethodPut, "/panel-api/boards/board-1"},
		{http.MethodDelete, "/panel-api/boards/board-1"},
		{http.MethodDelete, "/panel-api/process-definitions/process-1"},
		{http.MethodGet, "/panel-api/process-definitions/process-1/outra"},
		{http.MethodGet, "/panel-api/../auth/session"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := panelAPIThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode == http.StatusOK || len(service.calls) != 0 {
				t.Fatalf("rota fora do contrato não deveria chegar à API: %d, chamadas %d", response.StatusCode, len(service.calls))
			}
		})
	}
}

func TestPanelAPIRoutesRespondem404ForaDaListaNoCorpoDeErroDoBFF(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/mockoon-admin/environment"},
		{http.MethodGet, "/panel-api/boards"},
		{http.MethodDelete, "/panel-api/process-definitions/process-1"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{}

			response := panelAPIThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
			if response.Header.Get("Cache-Control") != "no-store" {
				t.Fatalf("o 404 do BFF não deveria ir para o cache: %v", response.Header)
			}
		})
	}
}

func TestPanelAPIRoutesLevamARevisaoNaIdaENaVolta(t *testing.T) {
	var seenIfMatch, seenCookie, seenAuthorization string
	api := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		seenIfMatch = r.Header.Get("If-Match")
		seenCookie = r.Header.Get("Cookie")
		seenAuthorization = r.Header.Get("Authorization")
		w.Header().Set("Content-Type", "application/json")
		w.Header().Set("ETag", `"4"`)
		w.Header().Set("Location", "/process-definitions/process-1")
		w.WriteHeader(http.StatusOK)
		_, _ = w.Write([]byte(`{"id":"process-1","revision":4}`))
	}))
	t.Cleanup(api.Close)
	client := relay.NewClient(api.URL, api.Client(), panelAPIMaxReplyBytes)
	routes := func(sessions *core.Sessions, sessionCookies cookies, _ relayer) relayRoutes {
		return panelAPIRelay(sessions, sessionCookies, client)
	}
	request := writingFromPanel(httptest.NewRequest(http.MethodPut, "/panel-api/process-definitions/process-1", strings.NewReader(`{"revision":4}`)))
	request.Header.Set("If-Match", `"3"`)

	response := serveThrough(routes, &stubRelay{}, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusOK || string(body) != `{"id":"process-1","revision":4}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if seenIfMatch != `"3"` || seenAuthorization != "Bearer token-da-ana" || seenCookie != "" {
		t.Fatalf("a API deveria receber If-Match e Bearer, sem cookie: %q %q %q", seenIfMatch, seenAuthorization, seenCookie)
	}
	if response.Header.Get("ETag") != `"4"` || response.Header.Get("Location") != "/panel-api/process-definitions/process-1" ||
		response.Header.Get("Content-Type") != "application/json" {
		t.Fatalf("cabeçalhos inesperados: %v", response.Header)
	}
}

func TestPanelAPIRoutesRepassamOConflitoDeRevisaoComOCorpo(t *testing.T) {
	problem := `{"title":"Revisão desatualizada","status":412}`
	service := &stubRelay{reply: relay.Reply{
		Status: http.StatusPreconditionFailed,
		Header: http.Header{"Content-Type": {"application/problem+json"}},
		Body:   []byte(problem),
	}}

	response := panelAPIThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(http.MethodPut, "/panel-api/process-definitions/process-1", strings.NewReader(`{}`))))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusPreconditionFailed || string(body) != problem {
		t.Fatalf("esperava o 412 da API como veio, recebido %d %s", response.StatusCode, body)
	}
	if response.Header.Get("Content-Type") != "application/problem+json" {
		t.Fatalf("tipo de conteúdo inesperado: %q", response.Header.Get("Content-Type"))
	}
}

func TestPanelAPIRoutesAceitamDefinicaoMaiorQueOTetoDoAccess(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	definition := strings.Repeat("a", accessMaxRequestBytes+1)

	response := panelAPIThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(http.MethodPost, "/panel-api/process-definitions", strings.NewReader(definition))))

	if response.StatusCode != http.StatusOK || len(service.calls) != 1 || len(service.calls[0].Body) != len(definition) {
		t.Fatalf("esperava a definição inteira repassada, recebido %d", response.StatusCode)
	}
}

func TestPanelAPIRoutesRecusamCorpoAcimaDoTeto(t *testing.T) {
	service := &stubRelay{}
	definition := strings.Repeat("a", panelAPIMaxRequestBytes+1)

	response := panelAPIThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(http.MethodPut, "/panel-api/process-definitions/process-1", strings.NewReader(definition))))

	if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
		t.Fatalf("esperava 413, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 0 {
		t.Fatal("corpo grande demais não deveria chegar à API")
	}
}

func TestPanelAPIRoutesRenovamOTokenRecusadoERepetemUmaVez(t *testing.T) {
	service := &stubRelay{
		reply:    relay.Reply{Status: http.StatusOK, Body: []byte(`[]`)},
		failWith: map[string]error{"token-da-ana": core.ErrUnauthenticated},
	}
	provider := &stubProvider{refreshed: core.Tokens{AccessToken: "token-novo", IDToken: "id-novo", ExpiresIn: 3600e9}}

	response := panelAPIThrough(service, provider, signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/process-definitions", nil)))

	if response.StatusCode != http.StatusOK {
		t.Fatalf("esperava 200 depois de renovar, recebido %d", response.StatusCode)
	}
	if strings.Join(service.tokens, ",") != "token-da-ana,token-novo" {
		t.Fatalf("esperava uma repetição com o token novo, chamadas com %v", service.tokens)
	}
	if cookie := cookieNamed(response, accessCookie); cookie == nil || cookie.Value != "token-novo" {
		t.Fatalf("esperava o cookie do token novo, recebido %+v", cookie)
	}
}

func TestPanelAPIRoutesSemSessaoRespondem401ELimpamOsCookies(t *testing.T) {
	service := &stubRelay{}

	response := panelAPIThrough(service, &stubProvider{}, httptest.NewRequest(http.MethodGet, "/panel-api/process-definitions", nil))

	if response.StatusCode != http.StatusUnauthorized || errorCode(t, response) != "unauthenticated" {
		t.Fatalf("esperava 401, recebido %d", response.StatusCode)
	}
	if cookie := cookieNamed(response, refreshCookie); cookie == nil || cookie.MaxAge >= 0 {
		t.Fatalf("esperava o cookie de refresh apagado, recebido %+v", cookie)
	}
	if len(service.calls) != 0 {
		t.Fatal("sem sessão, a API não deveria ser chamada")
	}
}

func TestPanelAPIRoutesComAAPIForaDoArRespondem502SemVazarODetalhe(t *testing.T) {
	internal := errors.New("dial tcp 10.0.0.7:4010: connection refused")
	service := &stubRelay{failWith: map[string]error{"token-da-ana": internal}}

	response := panelAPIThrough(service, &stubProvider{}, signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/process-definitions", nil)))

	var body errorResponse
	if err := json.NewDecoder(response.Body).Decode(&body); err != nil {
		t.Fatalf("corpo de erro ilegível: %v", err)
	}
	if response.StatusCode != http.StatusBadGateway || body.Error.Code != "panel_api_unavailable" ||
		body.Error.Message != "Não foi possível falar com a API do painel agora" {
		t.Fatalf("esperava 502 panel_api_unavailable, recebido %d %+v", response.StatusCode, body)
	}
}
