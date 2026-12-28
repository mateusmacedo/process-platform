package main

import (
	"bytes"
	"context"
	"encoding/json"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/aws/aws-lambda-go/events"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"apps/backend/backoffice-bff/internal/core"
)

func TestRouterRespondeNoModoContainer(t *testing.T) {
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodGet, "/auth/session", nil)
	request.AddCookie(&http.Cookie{Name: idCookie, Value: "id"})

	newTestRouter(&stubProvider{profile: ana}).ServeHTTP(recorder, request)

	if recorder.Code != http.StatusOK {
		t.Fatalf("status esperado 200, recebido %d", recorder.Code)
	}
	var body sessionResponse
	if err := json.NewDecoder(recorder.Body).Decode(&body); err != nil {
		t.Fatalf("corpo não é JSON válido: %v", err)
	}
	if body.User != (sessionUser{DisplayName: "Ana", Email: "ana@example.com"}) {
		t.Fatalf("usuário inesperado: %+v", body.User)
	}
}

func TestRouterRespondeAoHealthcheck(t *testing.T) {
	for _, path := range []string{"/health", "/health/backoffice-bff"} {
		recorder := httptest.NewRecorder()
		newTestRouter(&stubProvider{}).ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, path, nil))

		if recorder.Code != http.StatusNoContent {
			t.Fatalf("status esperado 204 em %s, recebido %d", path, recorder.Code)
		}
	}
}

func TestRouterNaoRespondeASaudeDeOutroServico(t *testing.T) {
	recorder := httptest.NewRecorder()
	newTestRouter(&stubProvider{}).ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/health/backoffice", nil))

	if recorder.Code != http.StatusNotFound {
		t.Fatalf("status esperado 404, recebido %d", recorder.Code)
	}
}

func TestRouterRespondeNoModoLambda(t *testing.T) {
	event := events.APIGatewayV2HTTPRequest{
		RawPath: "/auth/session",
		Cookies: []string{refreshCookie + "=refresh"},
		RequestContext: events.APIGatewayV2HTTPRequestContext{
			HTTP: events.APIGatewayV2HTTPRequestContextHTTPDescription{
				Method: http.MethodGet,
				Path:   "/auth/session",
			},
		},
	}
	provider := &stubProvider{profile: ana, refreshed: core.Tokens{AccessToken: "novo", IDToken: "id-novo", ExpiresIn: time.Hour}}

	response, err := httpadapter.NewV2(newTestRouter(provider)).ProxyWithContext(context.Background(), event)
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if response.StatusCode != http.StatusOK {
		t.Fatalf("status esperado 200, recebido %d", response.StatusCode)
	}
	if len(response.Cookies) != 3 || !strings.HasPrefix(response.Cookies[0], accessCookie+"=novo") {
		t.Fatalf("a Lambda deveria devolver os três cookies da sessão renovada: %v", response.Cookies)
	}
}

func captureLogs(t *testing.T, level string) *bytes.Buffer {
	t.Helper()
	previous := slog.Default()
	t.Cleanup(func() { slog.SetDefault(previous) })
	var output bytes.Buffer
	slog.SetDefault(newLogger(&output, level))
	return &output
}

func TestRecoverPanicDevolve500GenericoELogaOPanic(t *testing.T) {
	output := captureLogs(t, "info")

	handler := recoverPanic(http.HandlerFunc(func(http.ResponseWriter, *http.Request) {
		panic("detalhe interno do panic")
	}))
	request := httptest.NewRequest(http.MethodGet, "/quebra", nil)
	request = request.WithContext(withRequestID(request.Context(), "req-1"))
	recorder := httptest.NewRecorder()
	handler.ServeHTTP(recorder, request)

	if recorder.Code != http.StatusInternalServerError {
		t.Fatalf("status esperado 500, recebido %d", recorder.Code)
	}
	if strings.Contains(recorder.Body.String(), "detalhe interno") {
		t.Fatalf("a resposta vazou o detalhe do panic: %s", recorder.Body.String())
	}
	var body errorResponse
	if err := json.NewDecoder(recorder.Body).Decode(&body); err != nil {
		t.Fatalf("corpo não é JSON válido: %v", err)
	}
	if want := (errorDetail{Code: "internal", Message: "Erro interno", RequestID: "req-1"}); body.Error != want {
		t.Fatalf("corpo esperado %+v, recebido %+v", want, body.Error)
	}
	lines := logLines(t, output)
	if len(lines) != 1 || lines[0]["message"] != "handler_panic" || lines[0]["path"] != "/quebra" {
		t.Fatalf("log inesperado: %v", lines)
	}
	if lines[0]["error"] != "detalhe interno do panic" || lines[0]["requestId"] != "req-1" {
		t.Fatalf("o log deveria guardar o detalhe do panic e o requestId: %v", lines[0])
	}
}

func TestRouterResumeARequisicaoComStatusRotaEDuracao(t *testing.T) {
	output := captureLogs(t, "info")

	router := newTestRouter(&stubProvider{})
	request := httptest.NewRequest(http.MethodGet, "/auth/session", nil)
	request.Header.Set("X-Request-Id", "req-7")
	router.ServeHTTP(httptest.NewRecorder(), request)
	router.ServeHTTP(httptest.NewRecorder(), httptest.NewRequest(http.MethodGet, healthPath, nil))
	router.ServeHTTP(httptest.NewRecorder(), httptest.NewRequest(http.MethodGet, ownHealthPath, nil))
	router.ServeHTTP(httptest.NewRecorder(), httptest.NewRequest(http.MethodGet, "/nao-existe", nil))

	lines := logLines(t, output)
	if len(lines) != 2 {
		t.Fatalf("esperava 2 resumos (a saúde vai para DEBUG): %v", lines)
	}
	first := lines[0]
	if first["message"] != "request_completed" || first["method"] != "GET" ||
		first["route"] != "GET /auth/session" || first["status"] != float64(401) ||
		first["requestId"] != "req-7" {
		t.Fatalf("resumo inesperado: %v", first)
	}
	if _, ok := first["durationMs"]; !ok {
		t.Fatalf("o resumo deveria ter durationMs: %v", first)
	}
	if lines[1]["route"] != "unmatched" || lines[1]["status"] != float64(404) {
		t.Fatalf("resumo do 404 inesperado: %v", lines[1])
	}
}

func TestRouterResumeAPartirDoPanicComStatus500(t *testing.T) {
	output := captureLogs(t, "info")

	mux := http.NewServeMux()
	mux.HandleFunc("GET /quebra", func(http.ResponseWriter, *http.Request) { panic("falha") })
	assignRequestID(logRequest(recoverPanic(mux))).ServeHTTP(
		httptest.NewRecorder(), httptest.NewRequest(http.MethodGet, "/quebra", nil))

	lines := logLines(t, output)
	if len(lines) != 2 || lines[1]["message"] != "request_completed" || lines[1]["status"] != float64(500) {
		t.Fatalf("o resumo deveria sair com status 500 depois do panic: %v", lines)
	}
	if id, _ := lines[0]["requestId"].(string); id == "" || id != lines[1]["requestId"] {
		t.Fatalf("as duas linhas deveriam levar o mesmo requestId: %v", lines)
	}
}

func TestRecoverPanicNaoEngoleErrAbortHandler(t *testing.T) {
	handler := recoverPanic(http.HandlerFunc(func(http.ResponseWriter, *http.Request) {
		panic(http.ErrAbortHandler)
	}))

	defer func() {
		if recovered := recover(); recovered != http.ErrAbortHandler {
			t.Fatalf("esperava o panic http.ErrAbortHandler, recebido %v", recovered)
		}
	}()
	handler.ServeHTTP(httptest.NewRecorder(), httptest.NewRequest(http.MethodGet, "/", nil))
}

func TestRouterLevaOsIdentificadoresDaRotaNaLinhaDoPedido(t *testing.T) {
	longID := strings.Repeat("w", maxCorrelationValueLength+1)
	cases := []struct {
		label string
		path  string
		want  map[string]string
	}{
		{"cartão do board", "/panel-api/v1/workspaces/ws-1/cards/c-1/activity", map[string]string{"workspaceId": "ws-1", "cardId": "c-1"}},
		{"execução do run", "/panel-api/v1/workspaces/ws-1/runs/run-1/timeline", map[string]string{"workspaceId": "ws-1", "runId": "run-1"}},
		{"execuções do cartão", "/panel-api/v1/workspaces/ws-1/cards/c-1/runs", map[string]string{"workspaceId": "ws-1", "cardId": "c-1"}},
		{"tarefa, sem cartão nem execução no caminho", "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1", map[string]string{"workspaceId": "ws-1"}},
		{"id acima do teto fica fora", "/panel-api/v1/workspaces/" + longID + "/runs", map[string]string{}},
		{"rota fora da lista", "/panel-api/v1/workspaces/ws-1/nao-existe", map[string]string{}},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			output := captureLogs(t, "info")

			newExecutionServices().router().ServeHTTP(httptest.NewRecorder(), signedIn(httptest.NewRequest(http.MethodGet, test.path, nil)))

			summary := requestSummary(t, output)
			for _, key := range correlationPathValues {
				value, present := summary[key]
				want, expected := test.want[key]
				if present != expected || (expected && value != want) {
					t.Errorf("%s = %v (presente %v), esperava %q (presente %v)", key, value, present, want, expected)
				}
			}
		})
	}
}

func TestRouterLevaOWorkspaceDoCanalDeTempoRealNaLinhaDoPedido(t *testing.T) {
	output := captureLogs(t, "info")

	realtimeRouter(&stubProvider{}, newRealtimeOwners()).ServeHTTP(httptest.NewRecorder(),
		httptest.NewRequest(http.MethodGet, realtimeStreamPath+"?"+boardStream, nil))

	summary := requestSummary(t, output)
	if summary["route"] != "GET "+realtimeStreamPath || summary["status"] != float64(http.StatusUnauthorized) || summary["workspaceId"] != "ws-1" {
		t.Fatalf("o resumo do canal deveria levar o workspace da consulta: %v", summary)
	}
}

func requestSummary(t *testing.T, output *bytes.Buffer) map[string]any {
	t.Helper()
	for _, line := range logLines(t, output) {
		if line["message"] == "request_completed" {
			return line
		}
	}
	t.Fatalf("nenhuma linha request_completed: %s", output.String())
	return nil
}
