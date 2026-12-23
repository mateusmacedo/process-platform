package httpcall

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"go.opentelemetry.io/otel"
	"go.opentelemetry.io/otel/baggage"
	"go.opentelemetry.io/otel/propagation"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"

	"apps/backend/activity-worker/internal/core"
)

const testEffectKey = "ws/run/act/1"

type fakeSecrets struct {
	value string
	found bool
	err   error
	calls atomic.Int32
}

func (f *fakeSecrets) ConnectionSecret(context.Context, string, string) (string, bool, error) {
	f.calls.Add(1)
	return f.value, f.found, f.err
}

func requestTo(destination string, input map[string]any) core.Request {
	return core.Request{
		WorkspaceID:  "ws",
		RunID:        "run",
		ActivationID: "act",
		EffectKey:    testEffectKey,
		Activity:     core.ActivityRef{Name: "http.request", Version: 1},
		Connection:   core.Connection{ID: "c1", Type: core.ConnectionHTTP, Destination: destination, Capacity: 5},
		Input:        input,
	}
}

func allowed(server *httptest.Server, secretReader SecretReader) *Connector {
	return New(secretReader, Options{PrivateAllowlist: []string{server.Listener.Addr().String()}})
}

func requireCallError(t *testing.T, err error, outcome core.CallOutcome, code string) *core.CallError {
	t.Helper()
	var callErr *core.CallError
	if !errors.As(err, &callErr) {
		t.Fatalf("erro %v não é *core.CallError", err)
	}
	if callErr.Outcome != outcome || callErr.Code != code {
		t.Fatalf("falha %d %s, esperava %d %s (%v)", callErr.Outcome, callErr.Code, outcome, code, err)
	}
	return callErr
}

func TestExecuteChamaODestinoComCorpoSegredoEIdempotencia(t *testing.T) {
	var got *http.Request
	var gotBody string
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		got, gotBody = r.Clone(context.Background()), string(body)
		w.WriteHeader(http.StatusCreated)
		_, _ = io.WriteString(w, `{"id":"p1"}`)
	}))
	t.Cleanup(server.Close)
	secretReader := &fakeSecrets{value: "Bearer abc", found: true}
	request := requestTo(server.URL+"/base?a=1", map[string]any{"method": "POST", "path": "/pedidos?b=2", "body": `{"n":1}`, "contentType": "application/json"})
	request.Connection.AuthHeader = "Authorization"
	request.Connection.SecretConfigured = true
	request.Connection.IdempotencyHeader = "Idempotency-Key"

	result, err := allowed(server, secretReader).Execute(context.Background(), request)

	if err != nil {
		t.Fatalf("Execute: %v", err)
	}
	if result.Output["status"] != http.StatusCreated || result.Output["body"] != `{"id":"p1"}` || result.Effect.Summary != "HTTP 201" {
		t.Fatalf("resultado %+v", result)
	}
	checks := map[string]string{
		"método":        got.Method + " " + got.URL.Path + "?" + got.URL.RawQuery,
		"corpo":         gotBody,
		"tipo":          got.Header.Get("Content-Type"),
		"segredo":       got.Header.Get("Authorization"),
		"idempotência":  got.Header.Get("Idempotency-Key"),
		"identificação": got.Header.Get("User-Agent"),
	}
	want := map[string]string{
		"método":        "POST /base/pedidos?a=1&b=2",
		"corpo":         `{"n":1}`,
		"tipo":          "application/json",
		"segredo":       "Bearer abc",
		"idempotência":  sha256Hex(testEffectKey),
		"identificação": userAgent,
	}
	for name, value := range want {
		if checks[name] != value {
			t.Errorf("%s = %q, esperava %q", name, checks[name], value)
		}
	}
}

func sha256Hex(value string) string {
	sum := sha256.Sum256([]byte(value))
	return hex.EncodeToString(sum[:])
}

func TestExecuteNaoMandaAEffectKeyCruaAoDestino(t *testing.T) {
	var headers http.Header
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		headers = r.Header.Clone()
		w.WriteHeader(http.StatusOK)
	}))
	t.Cleanup(server.Close)
	request := requestTo(server.URL, map[string]any{"method": "POST", "path": "/"})
	request.Connection.IdempotencyHeader = "Idempotency-Key"

	_, err := allowed(server, &fakeSecrets{}).Execute(context.Background(), request)

	if err != nil {
		t.Fatalf("Execute: %v", err)
	}
	for name, values := range headers {
		if strings.Contains(strings.Join(values, ","), "ws/run/act") {
			t.Fatalf("o cabeçalho %s levou a effectKey crua: %v", name, values)
		}
	}
	if got := headers.Get("Idempotency-Key"); len(got) != 64 {
		t.Fatalf("idempotência %q, esperava 64 dígitos hexadecimais", got)
	}
}

func TestExecuteSemCorpoNaRespostaNemSegredoConfigurado(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Authorization") != "" {
			t.Error("mandou cabeçalho de segredo sem segredo configurado")
		}
		w.WriteHeader(http.StatusNoContent)
	}))
	t.Cleanup(server.Close)
	secretReader := &fakeSecrets{}
	request := requestTo(server.URL, map[string]any{"method": "DELETE", "path": "/pedidos/1"})
	request.Connection.AuthHeader = "Authorization"

	result, err := allowed(server, secretReader).Execute(context.Background(), request)

	if err != nil || result.Output["status"] != http.StatusNoContent || len(result.Output) != 1 || secretReader.calls.Load() != 0 {
		t.Fatalf("Execute = %+v, %v, leituras do segredo %d", result, err, secretReader.calls.Load())
	}
}

func TestExecuteNaoSegueORedirecionamento(t *testing.T) {
	var followed atomic.Bool
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/destino" {
			followed.Store(true)
		}
		http.Redirect(w, r, "/destino", http.StatusFound)
	}))
	t.Cleanup(server.Close)

	result, err := allowed(server, &fakeSecrets{}).Execute(context.Background(), requestTo(server.URL, map[string]any{"method": "GET", "path": "/origem"}))

	if err != nil || result.Output["status"] != http.StatusFound || followed.Load() {
		t.Fatalf("Execute = %+v, %v, seguiu %v", result, err, followed.Load())
	}
}

func TestExecuteClassificaOStatusDaResposta(t *testing.T) {
	cases := []struct {
		status  int
		outcome core.CallOutcome
		code    string
	}{
		{status: http.StatusNotFound, outcome: core.CallRefused, code: codeClientError},
		{status: http.StatusTooManyRequests, outcome: core.CallNotSent, code: codeThrottled},
		{status: http.StatusServiceUnavailable, outcome: core.CallUnanswered, code: codeServerError},
	}
	for _, tc := range cases {
		t.Run(http.StatusText(tc.status), func(t *testing.T) {
			server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(tc.status) }))
			t.Cleanup(server.Close)

			_, err := allowed(server, &fakeSecrets{}).Execute(context.Background(), requestTo(server.URL, map[string]any{"method": "GET", "path": "/"}))

			callErr := requireCallError(t, err, tc.outcome, tc.code)
			if tc.outcome == core.CallRefused && !strings.Contains(callErr.Message, "404") {
				t.Fatalf("mensagem sem o status: %q", callErr.Message)
			}
		})
	}
}

func TestExecuteTruncaOCorpoEm64KiB(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		_, _ = io.WriteString(w, strings.Repeat("a", maxBodyBytes+10))
	}))
	t.Cleanup(server.Close)

	result, err := allowed(server, &fakeSecrets{}).Execute(context.Background(), requestTo(server.URL, map[string]any{"method": "GET", "path": "/"}))

	if err != nil || len(result.Output["body"].(string)) != maxBodyBytes {
		t.Fatalf("Execute: %v, corpo de %d bytes", err, len(result.Output["body"].(string)))
	}
}

func TestExecuteRecusaDestinoInternoForaDasPortas80E443PelaPorta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		t.Error("a chamada chegou ao destino interno")
		w.WriteHeader(http.StatusOK)
	}))
	t.Cleanup(server.Close)
	_, port, _ := net.SplitHostPort(server.Listener.Addr().String())

	for _, destination := range []string{"http://localhost:" + port, "http://127.0.0.1:" + port, "http://[::1]:" + port} {
		t.Run(destination, func(t *testing.T) {
			_, err := New(&fakeSecrets{}, Options{}).Execute(context.Background(), requestTo(destination, map[string]any{"method": "GET", "path": "/"}))

			callErr := requireCallError(t, err, core.CallRefused, codeDestinationBlocked)
			if !strings.Contains(callErr.Message, blockedPortText) {
				t.Fatalf("recusa sem ser pela porta: %q", callErr.Message)
			}
		})
	}
}

func TestExecuteNomeQueNaoResolveENomeInternoEmPortaForaDas80E443TemAMesmaResposta(t *testing.T) {
	destinations := []string{"http://nao-existe.invalid:8080", "http://localhost:8080", "http://127.0.0.1:8080", "https://[::1]:8443", "http://10.0.0.1:25"}
	var first *core.CallError
	for _, destination := range destinations {
		t.Run(destination, func(t *testing.T) {
			_, err := New(&fakeSecrets{}, Options{}).Execute(context.Background(), requestTo(destination, map[string]any{"method": "GET", "path": "/"}))
			callErr := requireCallError(t, err, core.CallRefused, codeDestinationBlocked)
			if !strings.Contains(callErr.Message, blockedPortText) {
				t.Fatalf("recusa sem ser pela porta: %q", callErr.Message)
			}
			if first == nil {
				first = callErr
			}
			if callErr.Message != first.Message {
				t.Fatalf("mensagem %q, diferente da primeira %q", callErr.Message, first.Message)
			}
		})
	}
}
func TestExecuteRecusaDestinoPublicoForaDasPortas80E443(t *testing.T) {
	for _, destination := range []string{"http://93.184.216.34:25", "https://93.184.216.34:6379", "http://[2001:4860:4860::8888]:8443"} {
		t.Run(destination, func(t *testing.T) {
			_, err := New(&fakeSecrets{}, Options{}).Execute(context.Background(), requestTo(destination, map[string]any{"method": "POST", "path": "/"}))

			callErr := requireCallError(t, err, core.CallRefused, codeDestinationBlocked)
			if !strings.Contains(callErr.Message, blockedPortText) {
				t.Fatalf("mensagem sem a porta: %q", callErr.Message)
			}
		})
	}
}

func TestExecuteCabecalhoDaRespostaAcimaDoTetoFicaSemResposta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.Header().Set("X-Enorme", strings.Repeat("a", maxHeaderBytes+1024))
		w.WriteHeader(http.StatusOK)
	}))
	t.Cleanup(server.Close)

	_, err := allowed(server, &fakeSecrets{}).Execute(context.Background(), requestTo(server.URL, map[string]any{"method": "POST", "path": "/"}))

	requireCallError(t, err, core.CallUnanswered, codeNoResponse)
}

func TestNewLimitaOCabecalhoEAEsperaDaResposta(t *testing.T) {
	transport, _ := New(&fakeSecrets{}, Options{}).client.Client.Transport.(*http.Transport)

	if transport == nil || transport.MaxResponseHeaderBytes != 64*1024 || transport.ResponseHeaderTimeout != 20*time.Second || transport.Proxy != nil {
		t.Fatalf("transporte %+v", transport)
	}
}

func TestExecuteListaDeDestinosInternosLiberaSoOHostPortaListado(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(http.StatusOK) }))
	t.Cleanup(server.Close)
	_, port, _ := net.SplitHostPort(server.Listener.Addr().String())
	connector := New(&fakeSecrets{}, Options{PrivateAllowlist: []string{"LOCALHOST:" + port}})

	_, allowedErr := connector.Execute(context.Background(), requestTo("http://localhost:"+port, map[string]any{"method": "GET", "path": "/"}))
	_, otherErr := connector.Execute(context.Background(), requestTo("http://127.0.0.1:"+port, map[string]any{"method": "GET", "path": "/"}))

	if allowedErr != nil {
		t.Fatalf("destino liberado recusado: %v", allowedErr)
	}
	requireCallError(t, otherErr, core.CallRefused, codeDestinationBlocked)
}

func TestExecuteDestinoForaDoArNaoEnviou(t *testing.T) {
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("listen: %v", err)
	}
	address := listener.Addr().String()
	if err := listener.Close(); err != nil {
		t.Fatalf("close: %v", err)
	}
	connector := New(&fakeSecrets{}, Options{PrivateAllowlist: []string{address}})

	_, err = connector.Execute(context.Background(), requestTo("http://"+address, map[string]any{"method": "POST", "path": "/"}))

	requireCallError(t, err, core.CallNotSent, codeUnreachable)
}

func TestExecuteRespostaPerdidaDepoisDeEnviarFicaSemResposta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		conn, _, err := http.NewResponseController(w).Hijack()
		if err == nil {
			_ = conn.Close()
		}
	}))
	t.Cleanup(server.Close)
	request := requestTo(server.URL+"?token=segredo-na-query", map[string]any{"method": "POST", "path": "/pedidos"})

	_, err := allowed(server, &fakeSecrets{}).Execute(context.Background(), request)

	requireCallError(t, err, core.CallUnanswered, codeNoResponse)
	if strings.Contains(err.Error(), "segredo-na-query") {
		t.Fatalf("o endereço com a query foi para o erro: %v", err)
	}
}

func TestExecutePrazoVencidoDepoisDeEnviarFicaSemResposta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		<-r.Context().Done()
	}))
	t.Cleanup(server.Close)
	ctx, cancel := context.WithTimeout(context.Background(), 200*time.Millisecond)
	defer cancel()

	_, err := allowed(server, &fakeSecrets{}).Execute(ctx, requestTo(server.URL, map[string]any{"method": "POST", "path": "/lento"}))

	requireCallError(t, err, core.CallUnanswered, codeNoResponse)
}

func TestExecuteTrataOSegredoDaConexao(t *testing.T) {
	cases := []struct {
		name    string
		secrets *fakeSecrets
		outcome core.CallOutcome
		code    string
	}{
		{name: "segredo ausente", secrets: &fakeSecrets{}, outcome: core.CallRefused, code: codeSecretMissing},
		{name: "Secrets Manager fora do ar", secrets: &fakeSecrets{err: errors.New("indisponível")}, outcome: core.CallNotSent, code: codeSecretUnavailable},
		{name: "segredo com quebra de linha", secrets: &fakeSecrets{value: "a\r\nX-Injetado: 1", found: true}, outcome: core.CallRefused, code: codeInvalidConnection},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			request := requestTo("https://api.exemplo.com", map[string]any{"method": "GET", "path": "/"})
			request.Connection.AuthHeader = "Authorization"
			request.Connection.SecretConfigured = true

			_, err := New(tc.secrets, Options{}).Execute(context.Background(), request)

			requireCallError(t, err, tc.outcome, tc.code)
		})
	}
}

func TestExecuteRecusaEntradaEConexaoInvalidas(t *testing.T) {
	cases := []struct {
		name        string
		destination string
		input       map[string]any
		authHeader  string
		code        string
	}{
		{name: "método fora da lista", destination: "https://api.exemplo.com", input: map[string]any{"method": "TRACE", "path": "/"}, code: codeInvalidInput},
		{name: "caminho com outro host", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "https://interno/x"}, code: codeInvalidInput},
		{name: "caminho com host relativo", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "//interno/x"}, code: codeInvalidInput},
		{name: "caminho sem barra", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "pedidos"}, code: codeInvalidInput},
		{name: "caminho que sobe de pasta", destination: "https://api.exemplo.com/base", input: map[string]any{"method": "GET", "path": "/a/../../admin"}, code: codeInvalidInput},
		{name: "caminho com fragmento", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/a#b"}, code: codeInvalidInput},
		{name: "caminho que não é URL", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/%zz"}, code: codeInvalidInput},
		{name: "destino de outro esquema", destination: "ftp://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/"}, code: codeInvalidDestination},
		{name: "destino sem host", destination: "https://", input: map[string]any{"method": "GET", "path": "/"}, code: codeInvalidDestination},
		{name: "destino com usuário", destination: "https://u:p@api.exemplo.com", input: map[string]any{"method": "GET", "path": "/"}, code: codeInvalidDestination},
		{name: "cabeçalho de segredo inválido", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/"}, authHeader: "Nome Ruim", code: codeInvalidConnection},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			request := requestTo(tc.destination, tc.input)
			request.Connection.AuthHeader = tc.authHeader

			_, err := New(&fakeSecrets{}, Options{}).Execute(context.Background(), request)

			requireCallError(t, err, core.CallRefused, tc.code)
		})
	}
}

// WHY: o destino é de terceiro; o trace da atividade não pode sair nele.
func TestExecuteNaoEnviaContextoDeTraceAoDestino(t *testing.T) {
	provider := sdktrace.NewTracerProvider()
	previousProvider, previousPropagator := otel.GetTracerProvider(), otel.GetTextMapPropagator()
	otel.SetTracerProvider(provider)
	otel.SetTextMapPropagator(propagation.NewCompositeTextMapPropagator(propagation.TraceContext{}, propagation.Baggage{}))
	t.Cleanup(func() {
		otel.SetTracerProvider(previousProvider)
		otel.SetTextMapPropagator(previousPropagator)
		_ = provider.Shutdown(context.Background())
	})
	member, err := baggage.NewMember("pessoa", "ana")
	if err != nil {
		t.Fatalf("montar o baggage: %v", err)
	}
	bag, err := baggage.New(member)
	if err != nil {
		t.Fatalf("montar o baggage: %v", err)
	}
	ctx, span := provider.Tracer("test").Start(baggage.ContextWithBaggage(context.Background(), bag), "RunActivity:http.request.v1")
	defer span.End()
	received := make(chan http.Header, 1)
	server := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		received <- r.Header.Clone()
	}))
	t.Cleanup(server.Close)

	_, err = allowed(server, &fakeSecrets{}).Execute(ctx, requestTo(server.URL, map[string]any{"method": "GET", "path": "/pedidos"}))

	if err != nil {
		t.Fatalf("Execute: %v", err)
	}
	headers := <-received
	for _, name := range []string{"Traceparent", "Tracestate", "Baggage"} {
		if value := headers.Get(name); value != "" {
			t.Fatalf("o destino recebeu %s: %q", name, value)
		}
	}
}
