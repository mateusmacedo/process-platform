package main

import (
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"slices"
	"strings"
	"testing"
	"time"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

const runContractPath = "../../../run/openapi/openapi.yaml"

func runThrough(service *stubRelay, request *http.Request) *http.Response {
	return serveThrough(runRelay, service, &stubProvider{}, request)
}

func runRoutesFor(runURL string, client *http.Client) relayRoutesFor {
	return func(sessions *core.Sessions, sessionCookies cookies, _ relayer) relayRoutes {
		return runRelay(sessions, sessionCookies, relay.NewClient(runURL, forwardingRequestID(client), runMaxReplyBytes))
	}
}

func TestRunRoutesSeguemOContratoDoRun(t *testing.T) {
	contract := relayedOperations(t, contractOperations(t, runContractPath), changeLogOperation)
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do run: o formato do arquivo mudou")
	}

	for _, operation := range contract {
		if !slices.Contains(runRoutePatterns, operation) {
			t.Errorf("a operação %q do contrato do run não está na lista do BFF", operation)
		}
	}
	for _, pattern := range runRoutePatterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota %q da lista do BFF não está no contrato do run", pattern)
		}
	}
}

func TestRunRoutesLevamAsRotasDaListaSemOPrefixo(t *testing.T) {
	for _, pattern := range runRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := runThrough(service, writingFromPanel(httptest.NewRequest(method, path+"?cursor=c-1", nil)))

			if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
				t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
			}
			call := service.calls[0]
			if call.Method != method || call.Path != strings.TrimPrefix(path, panelAPIPrefix) ||
				call.Query != "cursor=c-1" || service.tokens[0] != "token-da-ana" {
				t.Fatalf("chamada inesperada: %+v com %v", call, service.tokens)
			}
		})
	}
}

func TestRunRoutesRepassamOsFiltrosDaListaSemMexer(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs?state=active&cursor=c%2F1", nil))

	response := runThrough(service, request)

	if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
		t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
	}
	if call := service.calls[0]; call.Path != "/v1/workspaces/ws-1/runs" || call.Query != "state=active&cursor=c%2F1" {
		t.Fatalf("chamada inesperada: %+v", call)
	}
}

func TestRunRoutesRecusamComNotFoundOQueNaoEstaNaLista(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/runs"},
		{http.MethodGet, "/panel-api/v1/runs"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/runs"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/runs/r-1"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/runs/r-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/runs/r-1/timeline"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs/r-1/cancellations"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs/r-1/pauses"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs/r-1/resumptions"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/runs/r-1/pauses"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs/r-1/messages"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs/r-1/ad-hoc-activities"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/runs/r-1/ad-hoc-activities/ad-hoc-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs/r-1/outra"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/cards/c-1/runs"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/cards/c-1/runs"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/cards/c-1/runs/r-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/boards/b-1/start-subscriptions"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards/b-1/start-subscriptions/k-1"},
		{http.MethodGet, "/panel-api/health"},
		{http.MethodGet, "/panel-api/v2/workspaces/ws-1/runs"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := runThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
			if len(service.calls) != 0 {
				t.Fatalf("rota fora da lista não deveria chegar ao run: %+v", service.calls)
			}
		})
	}
}

func TestRunRoutesLevamOsCabecalhosCertosNaIdaENaVolta(t *testing.T) {
	replyHeader := http.Header{
		"Content-Type": {"application/json"},
		"ETag":         {`"8"`},
		"Location":     {"/v1/workspaces/ws-1/runs/r-1"},
		"Set-Cookie":   {"interno=1"},
	}
	run, received := fakeService(t, http.StatusAccepted, replyHeader, []byte(`{"state":"cancelling"}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/runs/r-1/cancellations", strings.NewReader(`{"reason":"duplicada"}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-1")
	request.Header.Set("If-Match", `"7"`)
	request.Header.Set("Authorization", "Bearer do-navegador")
	request.Header.Set("X-Request-Id", "id-do-painel")

	response := serveThrough(runRoutesFor(run.URL, run.Client()), &stubRelay{}, &stubProvider{}, request)

	sent := received.header
	if sent.Get("Authorization") != "Bearer token-da-ana" || sent.Get("Idempotency-Key") != "chave-1" ||
		sent.Get("If-Match") != `"7"` || sent.Get("X-Request-Id") != "id-do-painel" {
		t.Fatalf("o run deveria receber o Bearer da sessão, a chave, a revisão e o id: %v", sent)
	}
	if sent.Get("Cookie") != "" {
		t.Fatalf("o cookie não chega ao run: %v", sent)
	}
	if received.path != "/v1/workspaces/ws-1/runs/r-1/cancellations" || string(received.body) != `{"reason":"duplicada"}` {
		t.Fatalf("o run deveria receber o caminho sem o prefixo e o corpo inteiro: %s %s", received.path, received.body)
	}
	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusAccepted || string(body) != `{"state":"cancelling"}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if response.Header.Get("ETag") != `"8"` || response.Header.Get("Location") != "/panel-api/v1/workspaces/ws-1/runs/r-1" {
		t.Fatalf("o ETag e o Location deveriam voltar, o Location sob o prefixo do BFF: %v", response.Header)
	}
	if len(response.Header.Values("Set-Cookie")) != 0 {
		t.Fatalf("o Set-Cookie do run não volta ao painel: %v", response.Header)
	}
}

func TestRunRoutesRepassamOErroDoRunComoVeio(t *testing.T) {
	cases := []struct {
		label  string
		method string
		path   string
		status int
		body   string
	}{
		{"execução encerrada", http.MethodPost, "/panel-api/v1/workspaces/ws-1/runs/r-1/cancellations", http.StatusConflict,
			`{"error":{"code":"run_closed","message":"A execução já terminou","requestId":"r-1"}}`},
		{"execução pausada", http.MethodPost, "/panel-api/v1/workspaces/ws-1/runs/r-1/pauses", http.StatusConflict,
			`{"error":{"code":"run_paused","message":"A execução já está pausada","requestId":"r-2"}}`},
		{"execução não pausada", http.MethodPost, "/panel-api/v1/workspaces/ws-1/runs/r-1/resumptions", http.StatusConflict,
			`{"error":{"code":"run_not_paused","message":"A execução não está pausada","requestId":"r-3"}}`},
		{"mensagem que a etapa não espera", http.MethodPost, "/panel-api/v1/workspaces/ws-1/runs/r-1/messages", http.StatusConflict,
			`{"error":{"code":"activation_not_waiting","message":"A etapa não espera essa mensagem","requestId":"r-7"}}`},
		{"sem permissão", http.MethodPost, "/panel-api/v1/workspaces/ws-1/runs/r-1/cancellations", http.StatusForbidden,
			`{"error":{"code":"forbidden","message":"Sem permissão","requestId":"r-4"}}`},
		{"início ainda pendente", http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs/r-1", http.StatusNotFound,
			`{"error":{"code":"not_found","message":"Execução não encontrada","requestId":"r-5"}}`},
		{"erro interno", http.MethodGet, "/panel-api/v1/workspaces/ws-1/cards/c-1/runs", http.StatusInternalServerError,
			`{"error":{"code":"internal","message":"Erro interno","requestId":"r-6"}}`},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: test.status, Header: jsonHeader(), Body: []byte(test.body)}}

			response := runThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, strings.NewReader(`{}`))))

			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != test.status || string(body) != test.body {
				t.Fatalf("esperava o erro do run como veio, recebido %d %s", response.StatusCode, body)
			}
		})
	}
}

func TestRunRoutesRecusamCorpoAcimaDoTeto(t *testing.T) {
	service := &stubRelay{}
	body := strings.Repeat("a", runMaxRequestBytes+1)

	response := runThrough(service, writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/runs/r-1/cancellations", strings.NewReader(body))))

	if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
		t.Fatalf("esperava 413 payload_too_large, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 0 {
		t.Fatal("corpo grande demais não deveria chegar ao run")
	}
}

func TestRunRoutesComORunForaDoArRespondem502NoCorpoDoBFF(t *testing.T) {
	internal := errors.New("dial tcp 10.0.0.9:443: connection refused")
	service := &stubRelay{failWith: map[string]error{"token-da-ana": internal}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/runs", nil))
	request.Header.Set("X-Request-Id", "id-do-painel")

	response := runThrough(service, request)

	body, _ := io.ReadAll(response.Body)
	want := `{"error":{"code":"run_unavailable","message":"Não foi possível falar com o serviço de execuções agora","requestId":"id-do-painel"}}`
	if response.StatusCode != http.StatusBadGateway || strings.TrimSpace(string(body)) != want {
		t.Fatalf("esperava 502 run_unavailable sem o detalhe, recebido %d %s", response.StatusCode, body)
	}
}

func TestRunTimeoutNaoFicaAbaixoDoDoBoardEFicaAbaixoDoLimiteDaFuncao(t *testing.T) {
	const functionTimeout = 29 * time.Second

	if runTimeout < boardTimeout {
		t.Fatalf("o prazo de %s é menor que o do board (%s), que cobre a partida a frio medida", runTimeout, boardTimeout)
	}
	if worst := runTimeout + providerTimeout + runTimeout; worst >= functionTimeout {
		t.Fatalf("chamar, renovar e chamar de novo leva até %s, acima dos %s da função", worst, functionTimeout)
	}
}
