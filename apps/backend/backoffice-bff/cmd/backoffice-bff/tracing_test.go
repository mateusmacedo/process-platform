package main

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"strconv"
	"strings"
	"testing"
	"time"

	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/sdk/trace/tracetest"
	"go.opentelemetry.io/otel/trace"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

const (
	browserTraceID = "0af7651916cd43dd8448eb211c80319c"
	boardsOfWs1    = "/panel-api/v1/workspaces/ws-1/boards"
)

func inMemoryTracing(t *testing.T) (*tracing, *tracetest.InMemoryExporter) {
	t.Helper()
	exporter := tracetest.NewInMemoryExporter()
	traces := newTracing(sdktrace.WithSyncer(exporter))
	t.Cleanup(func() { _ = traces.shutdown(context.Background()) })
	return traces, exporter
}

func tracedBoardRouter(t *testing.T, traces *tracing, serviceURL string) http.Handler {
	t.Helper()
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		t.Fatalf("proteção de origem: %v", err)
	}
	sessions := core.NewSessions(&stubProvider{}, &stubAuthorizations{})
	client := traces.client(forwardingRequestID(&http.Client{Timeout: time.Second}))
	board := boardRelay(sessions, cookies{}, relay.NewClient(serviceURL, client, boardMaxReplyBytes))
	return traces.handler(newRouter(authHandlers{sessions: sessions, publicBaseURL: panelURL}, protection, board))
}

func serveRequest(handler http.Handler, request *http.Request) *httptest.ResponseRecorder {
	recorder := httptest.NewRecorder()
	handler.ServeHTTP(recorder, request)
	return recorder
}

func spanOfKind(t *testing.T, exporter *tracetest.InMemoryExporter, kind trace.SpanKind) tracetest.SpanStub {
	t.Helper()
	for _, span := range exporter.GetSpans() {
		if span.SpanKind == kind {
			return span
		}
	}
	t.Fatalf("nenhum span do tipo %s em %d spans", kind, len(exporter.GetSpans()))
	return tracetest.SpanStub{}
}

func attributeOf(span tracetest.SpanStub, key string) string {
	for _, attribute := range span.Attributes {
		if string(attribute.Key) == key {
			return attribute.Value.Emit()
		}
	}
	return ""
}

func isSampled(t *testing.T, traceparent string) bool {
	t.Helper()
	fields := strings.Split(traceparent, "-")
	if len(fields) != 4 {
		t.Fatalf("traceparent inválido: %q", traceparent)
	}
	flags, err := strconv.ParseUint(fields[3], 16, 8)
	if err != nil {
		t.Fatalf("flags inválidas em %q: %v", traceparent, err)
	}
	return trace.TraceFlags(flags).IsSampled()
}

func TestTracingRecusaOContextoDoNavegadorERepassaOProprioAoServico(t *testing.T) {
	service, received := fakeService(t, http.StatusOK, nil, []byte(`[]`))
	traces, exporter := inMemoryTracing(t)
	request := signedIn(httptest.NewRequest(http.MethodGet, boardsOfWs1, nil))
	request.Header.Set("traceparent", "00-"+browserTraceID+"-b7ad6b7169203331-01")
	request.Header.Set("tracestate", "navegador=1")
	request.Header.Set("baggage", "pessoa=ana")

	response := serveRequest(tracedBoardRouter(t, traces, service.URL), request)

	if response.Code != http.StatusOK {
		t.Fatalf("status esperado 200, recebido %d", response.Code)
	}
	server := spanOfKind(t, exporter, trace.SpanKindServer)
	if server.Parent.IsValid() || len(server.Links) != 0 || server.SpanContext.TraceID().String() == browserTraceID {
		t.Fatalf("o contexto do navegador não pode valer: pai %v, links %v", server.Parent, server.Links)
	}
	client := spanOfKind(t, exporter, trace.SpanKindClient)
	want := fmt.Sprintf("00-%s-%s-", server.SpanContext.TraceID(), client.SpanContext.SpanID())
	if got := received.header.Get("traceparent"); !strings.HasPrefix(got, want) || !isSampled(t, got) {
		t.Fatalf("o serviço deveria receber o contexto do BFF %q, recebeu %q", want, got)
	}
	if received.header.Get("tracestate") != "" || received.header.Get("baggage") != "" {
		t.Fatalf("tracestate e baggage não seguem: %v", received.header)
	}
}

func TestTracingNomeiaOSpanEALinhaDoPedidoPeloModeloDaRota(t *testing.T) {
	service, _ := fakeService(t, http.StatusOK, nil, []byte(`[]`))
	traces, exporter := inMemoryTracing(t)
	output := captureLogs(t, "info")

	serveRequest(tracedBoardRouter(t, traces, service.URL), signedIn(httptest.NewRequest(http.MethodGet, boardsOfWs1, nil)))

	server := spanOfKind(t, exporter, trace.SpanKindServer)
	const route = "/panel-api/v1/workspaces/{workspaceId}/boards"
	if attributeOf(server, "http.route") != route || server.Name != "GET "+route {
		t.Fatalf("span %q com http.route %q", server.Name, attributeOf(server, "http.route"))
	}
	summary := requestSummary(t, output)
	if summary["route"] != "GET "+route {
		t.Fatalf("a linha do pedido perdeu a rota: %v", summary["route"])
	}
	if summary["traceId"] != server.SpanContext.TraceID().String() || summary["spanId"] != server.SpanContext.SpanID().String() {
		t.Fatalf("a linha do pedido deveria levar os ids do span: %v", summary)
	}
}

func TestTracingNaoRastreiaSaudeRetornoDoLoginNemTempoReal(t *testing.T) {
	traces, exporter := inMemoryTracing(t)
	router := tracedBoardRouter(t, traces, "http://localhost:1")
	paths := []string{
		"/health",
		callbackPath + "?code=codigo-do-oauth",
		"/" + callbackPath + "?code=codigo-do-oauth",
		callbackPath + "/?code=codigo-do-oauth",
		realtimeStreamPath + "?workspaceId=ws-1",
	}

	for _, path := range paths {
		serveRequest(router, httptest.NewRequest(http.MethodGet, panelURL+path, nil))
	}

	if spans := exporter.GetSpans(); len(spans) != 0 {
		t.Fatalf("nenhuma dessas rotas gera span, vieram %d: %s", len(spans), spans[0].Name)
	}
}

func TestTracingMandaSemAmostragemAChamadaSemPedidoRastreado(t *testing.T) {
	service, received := fakeService(t, http.StatusOK, nil, nil)
	traces, exporter := inMemoryTracing(t)
	request, err := http.NewRequestWithContext(context.Background(), http.MethodGet, service.URL+"/v1/changes", nil)
	if err != nil {
		t.Fatalf("montar o pedido: %v", err)
	}

	response, err := traces.client(&http.Client{Timeout: time.Second}).Do(request)

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	_ = response.Body.Close()
	if got := received.header.Get("traceparent"); isSampled(t, got) {
		t.Fatalf("a chamada sem pedido não pode ser amostrada: %q", got)
	}
	if spans := exporter.GetSpans(); len(spans) != 0 {
		t.Fatalf("nenhum span deveria ser gravado, vieram %d", len(spans))
	}
}

func TestTracingNaoGravaTokenCookieCabecalhoNemCorpo(t *testing.T) {
	const secretBody, secretHeader, secretReply = "segredo-no-corpo", "segredo-no-cabecalho", "segredo-na-resposta"
	service, _ := fakeService(t, http.StatusInternalServerError, nil, []byte(secretReply))
	traces, exporter := inMemoryTracing(t)
	request := writingFromPanel(httptest.NewRequest(http.MethodPost, boardsOfWs1, strings.NewReader(secretBody)))
	request.Header.Set("X-Proof", secretHeader)

	serveRequest(tracedBoardRouter(t, traces, service.URL), request)

	spans := exporter.GetSpans()
	if len(spans) < 2 {
		t.Fatalf("esperava o span do servidor e o do cliente, vieram %d", len(spans))
	}
	for _, span := range spans {
		recorded := fmt.Sprintf("%s %v %v %v", span.Name, span.Attributes, span.Events, span.Status)
		for _, secret := range []string{"token-da-ana", "refresh-da-ana", secretBody, secretHeader, secretReply} {
			if strings.Contains(recorded, secret) {
				t.Fatalf("o span %s gravou %q: %s", span.Name, secret, recorded)
			}
		}
	}
}

func closedPortURL(t *testing.T) string {
	t.Helper()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("reservar uma porta: %v", err)
	}
	address := listener.Addr().String()
	_ = listener.Close()
	return "http://" + address
}

func silentCollectorURL(t *testing.T) string {
	t.Helper()
	release := make(chan struct{})
	collector := httptest.NewServer(http.HandlerFunc(func(http.ResponseWriter, *http.Request) { <-release }))
	t.Cleanup(collector.Close)
	t.Cleanup(func() { close(release) })
	return collector.URL
}

func TestTracingComOCollectorForaDoArNaoAtrasaOPedidoERespeitaOPrazoNoDesligamento(t *testing.T) {
	collectors := map[string]func(*testing.T) string{
		"recusa a conexão":      closedPortURL,
		"aceita e não responde": silentCollectorURL,
	}
	for name, collectorURL := range collectors {
		t.Run(name, func(t *testing.T) {
			captureLogs(t, "info")
			service, _ := fakeService(t, http.StatusOK, nil, []byte(`[]`))
			traces, err := startTracing(context.Background(), collectorURL(t))
			if err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			router := tracedBoardRouter(t, traces, service.URL)
			startedAt := time.Now()

			response := serveRequest(router, signedIn(httptest.NewRequest(http.MethodGet, boardsOfWs1, nil)))

			if elapsed := time.Since(startedAt); response.Code != http.StatusOK || elapsed > time.Second {
				t.Fatalf("status %d em %s", response.Code, elapsed)
			}
			startedAt = time.Now()
			_ = traces.shutdown(context.Background())
			if elapsed := time.Since(startedAt); elapsed > traceFlushTimeout+time.Second {
				t.Fatalf("o desligamento passou do prazo: %s", elapsed)
			}
		})
	}
}

func TestTracingSemEnderecoNaoMontaNadaNemEnviaTraceparent(t *testing.T) {
	service, received := fakeService(t, http.StatusOK, nil, []byte(`[]`))
	traces, err := startTracing(context.Background(), "")
	if err != nil || traces != nil {
		t.Fatalf("sem endereço não há tracing: %v, %v", traces, err)
	}

	response := serveRequest(tracedBoardRouter(t, traces, service.URL), signedIn(httptest.NewRequest(http.MethodGet, boardsOfWs1, nil)))

	if response.Code != http.StatusOK || received.header.Get("traceparent") != "" {
		t.Fatalf("status %d, traceparent %q", response.Code, received.header.Get("traceparent"))
	}
	if err := traces.shutdown(context.Background()); err != nil {
		t.Fatalf("desligar o que está desligado: %v", err)
	}
}

func TestStartTracingRecusaEnderecoQueNaoEUmaURL(t *testing.T) {
	if _, err := startTracing(context.Background(), "http://[::1"); err == nil {
		t.Fatal("esperava erro")
	}
}

func recordingCollector(t *testing.T) (string, <-chan string) {
	t.Helper()
	exports := make(chan string, 1)
	collector := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		exports <- fmt.Sprintf("%s %s com corpo: %t", r.Method, r.URL.Path, len(body) > 0)
	}))
	t.Cleanup(collector.Close)
	return collector.URL, exports
}

func TestBuildRouterEnviaOTraceDoPedidoAoCollectorNoDesligamento(t *testing.T) {
	captureLogs(t, "info")
	values := localEnvironment()
	collectorURL, exports := recordingCollector(t)
	values[envTracesEndpoint] = collectorURL

	router, stopTracing, err := buildRouter(context.Background(), environment(values), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if response := serveRequest(router, httptest.NewRequest(http.MethodGet, "/auth/session", nil)); response.Code != http.StatusUnauthorized {
		t.Fatalf("status esperado 401, recebido %d", response.Code)
	}
	if err := stopTracing(context.Background()); err != nil {
		t.Fatalf("a descarga falhou: %v", err)
	}
	select {
	case export := <-exports:
		if export != "POST /v1/traces com corpo: true" {
			t.Fatalf("envio inesperado: %s", export)
		}
	default:
		t.Fatal("nenhum trace chegou ao Collector")
	}
}

func TestLogTraceFailureAvisaComOErroDoEnvio(t *testing.T) {
	output := captureLogs(t, "info")

	logTraceFailure(errors.New("collector fora do ar"))

	if !strings.Contains(output.String(), `"message":"trace_export_failed"`) || !strings.Contains(output.String(), "collector fora do ar") {
		t.Fatalf("aviso inesperado: %s", output.String())
	}
}
