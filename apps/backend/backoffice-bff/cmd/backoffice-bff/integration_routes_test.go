package main

import (
	"bytes"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"slices"
	"strings"
	"testing"
	"time"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

const integrationContractPath = "../../../integration/openapi/openapi.yaml"

var errIntegrationDown = errors.New("detalhe interno do integration")

// WHY: o segredo de assinatura de teste tem a forma do real, para o teste pegar
// um vazamento de qualquer parte do corpo da criação.
const webhookSecretFixture = "whsec_fixture_nao_e_segredo_real_1234"

func integrationThrough(service *stubRelay, request *http.Request) *http.Response {
	return serveThrough(integrationRelay, service, &stubProvider{}, request)
}

func integrationRoutesFor(integrationURL string, client *http.Client) relayRoutesFor {
	return func(sessions *core.Sessions, sessionCookies cookies, _ relayer) relayRoutes {
		return integrationRelay(sessions, sessionCookies, relay.NewClient(integrationURL, forwardingRequestID(client), integrationMaxReplyBytes))
	}
}

// WHY: a rota de eventos de entrada é de máquina (token de cada integração, escopo de ingestão) e o painel nunca a
// usa: o BFF não a repassa, e o teste de paridade a trata como fora da lista de propósito.
var integrationMachineOnlyOperations = []string{
	"POST /panel-api/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/events",
}

func TestIntegrationRoutesSeguemOContratoDoIntegration(t *testing.T) {
	contract := relayedOperations(t, contractOperations(t, integrationContractPath))
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do integration: o formato do arquivo mudou")
	}

	for _, operation := range contract {
		if slices.Contains(integrationMachineOnlyOperations, operation) {
			continue
		}
		if !slices.Contains(integrationRoutePatterns, operation) {
			t.Errorf("a operação %q do contrato do integration não está na lista do BFF", operation)
		}
	}
	for _, pattern := range integrationRoutePatterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota %q da lista do BFF não está no contrato do integration", pattern)
		}
		if slices.Contains(integrationMachineOnlyOperations, pattern) {
			t.Errorf("a rota de máquina %q não pode estar na lista do BFF", pattern)
		}
	}
	for _, operation := range integrationMachineOnlyOperations {
		if !slices.Contains(contract, operation) {
			t.Errorf("a rota de máquina %q saiu do contrato do integration: tire-a desta lista", operation)
		}
	}
}

func TestIntegrationRoutesLevamAsRotasDaListaSemOPrefixo(t *testing.T) {
	for _, pattern := range integrationRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := integrationThrough(service, writingFromPanel(httptest.NewRequest(method, path+"?state=active", nil)))

			if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
				t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
			}
			call := service.calls[0]
			if call.Method != method || call.Path != strings.TrimPrefix(path, panelAPIPrefix) ||
				call.Query != "state=active" || service.tokens[0] != "token-da-ana" {
				t.Fatalf("chamada inesperada: %+v com %v", call, service.tokens)
			}
		})
	}
}

func TestIntegrationRoutesRecusamComNotFoundOQueNaoEstaNaLista(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/webhooks"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/webhooks/w-1"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/webhooks/w-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/webhooks/w-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/webhooks/w-1/deliveries"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/webhooks/w-1/deliveries/d-1/redeliveries"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/webhooks/w-1/deliveries/d-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/webhooks/w-1/secret"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/changes"},
		{http.MethodGet, "/panel-api/v2/workspaces/ws-1/webhooks"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := integrationThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
			if len(service.calls) != 0 {
				t.Fatalf("rota fora da lista não deveria chegar ao integration: %+v", service.calls)
			}
		})
	}
}

func TestIntegrationRoutesLevamOsCabecalhosCertosNaIdaENaVolta(t *testing.T) {
	replyHeader := http.Header{
		"Content-Type": {"application/json"},
		"ETag":         {`"1"`},
		"Location":     {"/v1/workspaces/ws-1/webhooks/wh-1"},
		"Set-Cookie":   {"interno=1"},
	}
	integration, received := fakeService(t, http.StatusCreated, replyHeader, []byte(`{"id":"wh-1"}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/webhooks", strings.NewReader(`{"url":"https://exemplo.test/hook"}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-1")
	request.Header.Set("Authorization", "Bearer do-navegador")
	request.Header.Set("X-Request-Id", "id-do-painel")

	response := serveThrough(integrationRoutesFor(integration.URL, integration.Client()), &stubRelay{}, &stubProvider{}, request)

	sent := received.header
	if sent.Get("Authorization") != "Bearer token-da-ana" || sent.Get("Idempotency-Key") != "chave-1" ||
		sent.Get("X-Request-Id") != "id-do-painel" {
		t.Fatalf("o integration deveria receber o Bearer da sessão, a chave e o id: %v", sent)
	}
	if sent.Get("Cookie") != "" {
		t.Fatalf("o cookie não chega ao integration: %v", sent)
	}
	if received.path != "/v1/workspaces/ws-1/webhooks" || received.method != http.MethodPost ||
		string(received.body) != `{"url":"https://exemplo.test/hook"}` {
		t.Fatalf("o integration deveria receber o caminho sem o prefixo e o corpo inteiro: %s %s", received.path, received.body)
	}
	if response.StatusCode != http.StatusCreated {
		t.Fatalf("esperava 201, recebido %d", response.StatusCode)
	}
	if response.Header.Get("Location") != panelAPIPrefix+"/v1/workspaces/ws-1/webhooks/wh-1" {
		t.Fatalf("o Location deveria voltar com o prefixo do BFF: %q", response.Header.Get("Location"))
	}
	if response.Header.Get("ETag") != `"1"` || len(response.Header.Values("Set-Cookie")) != 0 {
		t.Fatalf("o ETag deveria voltar, e o Set-Cookie do integration não: %v", response.Header)
	}
}

// WHY: as entradas externas usam o mesmo relay dos webhooks; a revisão da alteração (If-Match) e o Location da criação precisam cruzar o BFF nos dois sentidos.
func TestIntegrationRoutesEntradasExternasRepassamIfMatchELocation(t *testing.T) {
	created := http.Header{
		"ETag":     {`"2"`},
		"Location": {"/v1/workspaces/ws-1/inbound-integrations/ie-1"},
	}
	integration, received := fakeService(t, http.StatusCreated, created, []byte(`{"id":"ie-1"}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/inbound-integrations", strings.NewReader(`{"name":"Pagamentos"}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-entrada")

	response := serveThrough(integrationRoutesFor(integration.URL, integration.Client()), &stubRelay{}, &stubProvider{}, request)

	if received.path != "/v1/workspaces/ws-1/inbound-integrations" || received.header.Get("Idempotency-Key") != "chave-entrada" {
		t.Fatalf("o integration deveria receber o caminho sem o prefixo e a chave: %s %v", received.path, received.header)
	}
	if response.StatusCode != http.StatusCreated {
		t.Fatalf("esperava 201, recebido %d", response.StatusCode)
	}
	if response.Header.Get("Location") != panelAPIPrefix+"/v1/workspaces/ws-1/inbound-integrations/ie-1" {
		t.Fatalf("o Location deveria voltar com o prefixo do BFF: %q", response.Header.Get("Location"))
	}
	if response.Header.Get("ETag") != `"2"` {
		t.Fatalf("o ETag deveria voltar: %q", response.Header.Get("ETag"))
	}

	updated, sent := fakeService(t, http.StatusOK, http.Header{"ETag": {`"3"`}}, []byte(`{"id":"ie-1"}`))
	patch := writingFromPanel(httptest.NewRequest(http.MethodPatch,
		"/panel-api/v1/workspaces/ws-1/inbound-integrations/ie-1", strings.NewReader(`{"name":"Outro"}`)))
	patch.Header.Set("Content-Type", "application/json")
	patch.Header.Set("If-Match", `"2"`)

	response = serveThrough(integrationRoutesFor(updated.URL, updated.Client()), &stubRelay{}, &stubProvider{}, patch)

	if sent.path != "/v1/workspaces/ws-1/inbound-integrations/ie-1" || sent.header.Get("If-Match") != `"2"` {
		t.Fatalf("o integration deveria receber a revisão da alteração: %s %v", sent.path, sent.header)
	}
	if response.StatusCode != http.StatusOK || response.Header.Get("ETag") != `"3"` {
		t.Fatalf("esperava 200 com o ETag novo, recebido %d e %v", response.StatusCode, response.Header)
	}
}

func TestIntegrationRoutesLevamAsRevisoesDaAlteracaoERepassamOsErros(t *testing.T) {
	cases := []struct {
		label  string
		status int
		header string
		body   string
	}{
		{"revisão atual", http.StatusOK, "", `{"id":"wh-1"}`},
		{"revisão desatualizada", http.StatusPreconditionFailed, "", `{"error":{"code":"precondition_failed","message":"A inscrição mudou","requestId":"r-1"}}`},
		{"sem If-Match", http.StatusPreconditionRequired, "", `{"error":{"code":"precondition_required","message":"Envie a revisão","requestId":"r-2"}}`},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			integration, received := fakeService(t, test.status, jsonHeader(), []byte(test.body))
			request := writingFromPanel(httptest.NewRequest(http.MethodPatch,
				"/panel-api/v1/workspaces/ws-1/webhooks/wh-1", strings.NewReader(`{"enabled":false}`)))
			request.Header.Set("If-Match", `"1"`)
			request.Header.Set("Idempotency-Key", "chave-2")

			response := serveThrough(integrationRoutesFor(integration.URL, integration.Client()), &stubRelay{}, &stubProvider{}, request)

			if received.header.Get("If-Match") != `"1"` || received.header.Get("Idempotency-Key") != "chave-2" {
				t.Fatalf("o If-Match e a chave deveriam chegar ao integration: %v", received.header)
			}
			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != test.status || string(body) != test.body {
				t.Fatalf("o erro do integration deveria voltar como veio: %d %s", response.StatusCode, body)
			}
		})
	}
}

// WHY: a criação devolve o segredo de assinatura uma vez; o teste prova que o
// BFF o entrega ao painel e não o registra em log.
func TestIntegrationRoutesNaoRegistramOSegredoDaCriacaoNoLog(t *testing.T) {
	var logs bytes.Buffer
	previous := slog.Default()
	slog.SetDefault(slog.New(slog.NewJSONHandler(&logs, &slog.HandlerOptions{Level: slog.LevelDebug})))
	t.Cleanup(func() { slog.SetDefault(previous) })

	replyBody := `{"id":"wh-1","secret":"` + webhookSecretFixture + `"}`
	integration, _ := fakeService(t, http.StatusCreated, jsonHeader(), []byte(replyBody))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/webhooks", strings.NewReader(`{"url":"https://exemplo.test/hook"}`)))
	request.Header.Set("Content-Type", "application/json")

	response := serveThrough(integrationRoutesFor(integration.URL, integration.Client()), &stubRelay{}, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusCreated || !strings.Contains(string(body), webhookSecretFixture) {
		t.Fatalf("o painel deveria receber o segredo na criação: %d %s", response.StatusCode, body)
	}
	if strings.Contains(logs.String(), webhookSecretFixture) {
		t.Fatalf("o segredo de assinatura não pode aparecer no log do BFF: %s", logs.String())
	}
}

func TestIntegrationRoutesComOIntegrationForaDoArRespondem502NoCorpoDoBFF(t *testing.T) {
	service := &stubRelay{failWith: map[string]error{"token-da-ana": errIntegrationDown}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/webhooks", nil))

	response := integrationThrough(service, request)

	if response.StatusCode != http.StatusBadGateway || errorCode(t, response) != "integration_unavailable" {
		t.Fatalf("esperava 502 integration_unavailable, recebido %d", response.StatusCode)
	}
}

func TestIntegrationTimeoutFicaAbaixoDoLimiteDaFuncao(t *testing.T) {
	if integrationTimeout >= 29*time.Second {
		t.Fatalf("o prazo do integration (%s) precisa ficar abaixo dos 29 s da função", integrationTimeout)
	}
}
