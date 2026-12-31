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

const assistanceContractPath = "../../../assistance/openapi/openapi.yaml"

const instructionFixture = "texto-da-pessoa-que-nao-vai-para-o-log"

func assistanceThrough(service *stubRelay, request *http.Request) *http.Response {
	return serveThrough(assistanceRelay, service, &stubProvider{}, request)
}

func assistanceRoutesFor(assistanceURL string, client *http.Client) relayRoutesFor {
	return func(sessions *core.Sessions, sessionCookies cookies, _ relayer) relayRoutes {
		return assistanceRelay(sessions, sessionCookies, relay.NewClient(assistanceURL, forwardingRequestID(client), assistanceMaxReplyBytes))
	}
}

func TestAssistanceRoutesSeguemOContratoDoAssistance(t *testing.T) {
	contract := relayedOperations(t, contractOperations(t, assistanceContractPath), changeLogOperation)
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do assistance: o formato do arquivo mudou")
	}

	for _, operation := range contract {
		if !slices.Contains(assistanceRoutePatterns, operation) {
			t.Errorf("a operação %q do contrato do assistance não está na lista do BFF", operation)
		}
	}
	for _, pattern := range assistanceRoutePatterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota %q da lista do BFF não está no contrato do assistance", pattern)
		}
	}
}

func TestAssistanceRoutesLevamAsRotasDaListaSemOPrefixo(t *testing.T) {
	for _, pattern := range assistanceRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := assistanceThrough(service, writingFromPanel(httptest.NewRequest(method, path+"?afterPart=2", nil)))

			if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
				t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
			}
			call := service.calls[0]
			if call.Method != method || call.Path != strings.TrimPrefix(path, panelAPIPrefix) ||
				call.Query != "afterPart=2" || service.tokens[0] != "token-da-ana" {
				t.Fatalf("chamada inesperada: %+v com %v", call, service.tokens)
			}
		})
	}
}

func TestAssistanceRoutesRepassamAChaveARevisaoEOETag(t *testing.T) {
	assistance, received := fakeService(t, http.StatusOK, http.Header{"ETag": {`"2"`}}, []byte(`{}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPut,
		"/panel-api/v1/workspaces/ws-1/assistance/settings", strings.NewReader(`{"enabled":true}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-1")
	request.Header.Set("If-Match", `"1"`)

	response := serveThrough(assistanceRoutesFor(assistance.URL, assistance.Client()), &stubRelay{}, &stubProvider{}, request)

	if received.path != "/v1/workspaces/ws-1/assistance/settings" || received.header.Get("Idempotency-Key") != "chave-1" ||
		received.header.Get("If-Match") != `"1"` {
		t.Fatalf("o assistance deveria receber o caminho, a chave e a revisão: %s %v", received.path, received.header)
	}
	if response.StatusCode != http.StatusOK || response.Header.Get("ETag") != `"2"` {
		t.Fatalf("esperava 200 com o ETag, recebido %d e %v", response.StatusCode, response.Header)
	}
}

const resolutionPath = "/panel-api/v1/workspaces/ws-1/assistance/suggestions/s-1/resolution"

func resolutionRequest(body string) *http.Request {
	request := writingFromPanel(httptest.NewRequest(http.MethodPost, resolutionPath, strings.NewReader(body)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-1")
	return request
}

func TestAssistanceRoutesRelayTheResolutionWithItsKeyAndBody(t *testing.T) {
	sent := `{"resolution":"applied","validation":{"errors":0,"warnings":2}}`
	assistance, received := fakeService(t, http.StatusNoContent, http.Header{}, nil)

	response := serveThrough(assistanceRoutesFor(assistance.URL, assistance.Client()), &stubRelay{}, &stubProvider{}, resolutionRequest(sent))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("expected 204, got %d", response.StatusCode)
	}
	if received.method != http.MethodPost || received.path != "/v1/workspaces/ws-1/assistance/suggestions/s-1/resolution" ||
		received.header.Get("Idempotency-Key") != "chave-1" || string(received.body) != sent {
		t.Fatalf("unexpected call: %s %s %v %s", received.method, received.path, received.header, received.body)
	}
}

func TestAssistanceRoutesReturnTheResolutionConflictAsItCame(t *testing.T) {
	conflict := `{"error":{"code":"resolution_conflict","message":"x","requestId":"r"}}`
	assistance, _ := fakeService(t, http.StatusConflict, jsonHeader(), []byte(conflict))

	response := serveThrough(assistanceRoutesFor(assistance.URL, assistance.Client()), &stubRelay{}, &stubProvider{},
		resolutionRequest(`{"resolution":"discarded"}`))

	if response.StatusCode != http.StatusConflict || errorCode(t, response) != "resolution_conflict" {
		t.Fatalf("expected 409 resolution_conflict, got %d", response.StatusCode)
	}
}

func TestAssistanceRoutesNaoRegistramOPedidoNemASugestao(t *testing.T) {
	var logs bytes.Buffer
	previous := slog.Default()
	slog.SetDefault(slog.New(slog.NewJSONHandler(&logs, &slog.HandlerOptions{Level: slog.LevelDebug})))
	t.Cleanup(func() { slog.SetDefault(previous) })

	replyBody := `{"id":"s-1","explanation":"` + instructionFixture + `"}`
	assistance, _ := fakeService(t, http.StatusAccepted, jsonHeader(), []byte(replyBody))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/assistance/suggestions", strings.NewReader(`{"instruction":"`+instructionFixture+`"}`)))
	request.Header.Set("Content-Type", "application/json")

	response := serveThrough(assistanceRoutesFor(assistance.URL, assistance.Client()), &stubRelay{}, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusAccepted || string(body) != replyBody {
		t.Fatalf("o painel deveria receber a resposta como veio: %d %s", response.StatusCode, body)
	}
	if strings.Contains(logs.String(), instructionFixture) {
		t.Fatalf("o que a pessoa escreveu não pode aparecer no log do BFF: %s", logs.String())
	}
}

func TestAssistanceRoutesComOAssistanceForaDoArRespondem502(t *testing.T) {
	service := &stubRelay{failWith: map[string]error{"token-da-ana": errors.New("detalhe interno do assistance")}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/assistance/settings", nil))

	response := assistanceThrough(service, request)

	if response.StatusCode != http.StatusBadGateway || errorCode(t, response) != "assistance_unavailable" {
		t.Fatalf("esperava 502 assistance_unavailable, recebido %d", response.StatusCode)
	}
}

func TestAssistanceTimeoutFicaAbaixoDoLimiteDaFuncao(t *testing.T) {
	if assistanceTimeout >= 29*time.Second {
		t.Fatalf("o prazo do assistance (%s) precisa ficar abaixo dos 29 s da função", assistanceTimeout)
	}
}

const explanationsPattern = "GET /panel-api/v1/workspaces/{workspaceId}/assistance/explanations"

func TestAssistanceRoutesRelayTheExplanationWithItsQueryAndWithoutLoggingIt(t *testing.T) {
	if !slices.Contains(assistanceRoutePatterns, explanationsPattern) {
		t.Errorf("the route %q is missing from the BFF list", explanationsPattern)
	}
	var logs bytes.Buffer
	previous := slog.Default()
	slog.SetDefault(slog.New(slog.NewJSONHandler(&logs, &slog.HandlerOptions{Level: slog.LevelDebug})))
	t.Cleanup(func() { slog.SetDefault(previous) })

	replyBody := `{"cardId":"c-1","statements":[{"note":"` + instructionFixture + `"}]}`
	assistance, received := fakeService(t, http.StatusOK, jsonHeader(), []byte(replyBody))
	request := signedIn(httptest.NewRequest(http.MethodGet,
		"/panel-api/v1/workspaces/ws-1/assistance/explanations?cardId=c-1&runId=r-1", nil))

	response := serveThrough(assistanceRoutesFor(assistance.URL, assistance.Client()), &stubRelay{}, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusOK || string(body) != replyBody {
		t.Fatalf("expected the explanation as it came, got %d %s", response.StatusCode, body)
	}
	if received.method != http.MethodGet || received.path != "/v1/workspaces/ws-1/assistance/explanations" ||
		received.query != "cardId=c-1&runId=r-1" {
		t.Fatalf("unexpected call: %s %s %s", received.method, received.path, received.query)
	}
	if strings.Contains(logs.String(), instructionFixture) {
		t.Fatalf("the explanation must not reach the BFF log: %s", logs.String())
	}
}
