package outbound

import (
	"context"
	"errors"
	"net"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"go.opentelemetry.io/otel"
	"go.opentelemetry.io/otel/baggage"
	"go.opentelemetry.io/otel/propagation"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"

	"apps/backend/activity-worker/internal/core"
)

type fakeSecrets struct {
	value string
	found bool
	err   error
}

func (f *fakeSecrets) ConnectionSecret(context.Context, string, string) (string, bool, error) {
	return f.value, f.found, f.err
}

func requestTo(destination string) core.Request {
	return core.Request{
		WorkspaceID: "ws",
		EffectKey:   "ws/run/act/1",
		Connection:  core.Connection{ID: "c1", Type: core.ConnectionHTTP, Destination: destination, Capacity: 5},
	}
}

func allowed(server *httptest.Server, secretReader SecretReader) *Client {
	return New(secretReader, Options{PrivateAllowlist: []string{server.Listener.Addr().String()}})
}

// sendTo monta o endereço e faz a chamada, como um conector.
func sendTo(ctx context.Context, client *Client, request core.Request, method, path string) error {
	target, err := Target(request.Connection.Destination, path)
	if err != nil {
		return err
	}
	response, err := client.Send(ctx, request, Call{Method: method, Target: target})
	if err != nil {
		return err
	}
	return response.Body.Close()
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

func TestSendLevaOCorpoOSegredoEAIdempotenciaDaConexao(t *testing.T) {
	received := make(chan http.Header, 1)
	server := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) { received <- r.Header.Clone() }))
	t.Cleanup(server.Close)
	request := requestTo(server.URL)
	request.Connection.AuthHeader = "Authorization"
	request.Connection.SecretConfigured = true
	request.Connection.IdempotencyHeader = "Idempotency-Key"
	call := Call{Method: http.MethodPost, Target: server.URL, Body: "corpo", ContentType: "text/plain", Headers: http.Header{"X-Pedido": {"7"}}}

	response, err := allowed(server, &fakeSecrets{value: "Bearer abc", found: true}).Send(context.Background(), request, call)

	if err != nil {
		t.Fatalf("Send: %v", err)
	}
	defer response.Body.Close()
	got := <-received
	want := map[string]string{
		"Authorization": "Bearer abc", "Content-Type": "text/plain", "Content-Length": "5",
		"X-Pedido": "7", "User-Agent": UserAgent, "Idempotency-Key": idempotencyKey(request.EffectKey),
	}
	for name, value := range want {
		if got.Get(name) != value {
			t.Errorf("%s = %q, esperava %q", name, got.Get(name), value)
		}
	}
}

func TestSendNaoSegueORedirecionamento(t *testing.T) {
	calls := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		calls++
		w.Header().Set("Location", "http://169.254.169.254/")
		w.WriteHeader(http.StatusFound)
	}))
	t.Cleanup(server.Close)

	response, err := allowed(server, &fakeSecrets{}).Send(context.Background(), requestTo(server.URL), Call{Method: http.MethodGet, Target: server.URL})

	if err != nil {
		t.Fatalf("Send: %v", err)
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusFound || calls != 1 {
		t.Fatalf("estado %d em %d chamadas", response.StatusCode, calls)
	}
}

func TestSendRecusaOMetodoQueNaoExiste(t *testing.T) {
	err := sendTo(context.Background(), New(&fakeSecrets{}, Options{}), requestTo("https://api.exemplo.com/?token=segredo-na-query"), "GET /", "/")

	requireCallError(t, err, core.CallRefused, CodeInvalidInput)
	if strings.Contains(err.Error(), "segredo-na-query") {
		t.Fatalf("o endereço com a query foi para o erro: %v", err)
	}
}

func TestSendRecusaDestinoNasFaixasDaRedeInterna(t *testing.T) {
	destinations := []string{
		"http://localhost", "https://localhost", "http://127.0.0.1", "https://[::1]",
		"http://10.1.2.3", "http://172.16.0.1", "http://192.168.1.1", "http://169.254.169.254", "http://[fd00:ec2::254]",
		"http://0.1.2.3", "http://100.64.0.1", "http://192.0.0.8", "http://198.18.0.1", "http://240.0.0.1",
		"http://[fe80::1]", "http://[fc00::1]", "http://[fd12::1]",
		"http://[::ffff:127.0.0.1]", "http://[::ffff:10.0.0.1]", "http://[64:ff9b::a00:1]", "http://[64:ff9b:1::1]",
		"http://[2002:a00:1::1]", "http://[::7f00:1]", "http://[::ffff:0:7f00:1]", "http://[fec0::1]", "http://[100::1]",
		"http://[2001:db8::1]", "http://192.88.99.1", "http://192.0.2.1", "http://198.51.100.1", "http://203.0.113.1",
	}
	client := New(&fakeSecrets{}, Options{})
	for _, destination := range destinations {
		t.Run(destination, func(t *testing.T) {
			err := sendTo(context.Background(), client, requestTo(destination), "GET", "/")

			callErr := requireCallError(t, err, core.CallRefused, CodeDestinationBlocked)
			if !strings.Contains(callErr.Message, unusableDestinationText) {
				t.Fatalf("recusa sem a mensagem neutra do destino: %q (%v)", callErr.Message, err)
			}
		})
	}
}

func TestSendRecusaDestinoInternoForaDasPortas80E443PelaPorta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		t.Error("a chamada chegou ao destino interno")
		w.WriteHeader(http.StatusOK)
	}))
	t.Cleanup(server.Close)
	_, port, _ := net.SplitHostPort(server.Listener.Addr().String())

	for _, destination := range []string{"http://localhost:" + port, "http://127.0.0.1:" + port, "http://[::1]:" + port} {
		t.Run(destination, func(t *testing.T) {
			err := sendTo(context.Background(), New(&fakeSecrets{}, Options{}), requestTo(destination), "GET", "/")

			callErr := requireCallError(t, err, core.CallRefused, CodeDestinationBlocked)
			if !strings.Contains(callErr.Message, blockedPortText) {
				t.Fatalf("recusa sem ser pela porta: %q", callErr.Message)
			}
		})
	}
}

func TestSendNomeQueNaoResolveENomeInternoEmPortaForaDas80E443TemAMesmaResposta(t *testing.T) {
	destinations := []string{"http://nao-existe.invalid:8080", "http://localhost:8080", "http://127.0.0.1:8080", "https://[::1]:8443", "http://10.0.0.1:25"}
	var first *core.CallError
	for _, destination := range destinations {
		t.Run(destination, func(t *testing.T) {
			err := sendTo(context.Background(), New(&fakeSecrets{}, Options{}), requestTo(destination), "GET", "/")
			callErr := requireCallError(t, err, core.CallRefused, CodeDestinationBlocked)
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

func TestSendRecusaDestinoPublicoForaDasPortas80E443(t *testing.T) {
	for _, destination := range []string{"http://93.184.216.34:25", "https://93.184.216.34:6379", "http://[2001:4860:4860::8888]:8443"} {
		t.Run(destination, func(t *testing.T) {
			err := sendTo(context.Background(), New(&fakeSecrets{}, Options{}), requestTo(destination), "POST", "/")

			callErr := requireCallError(t, err, core.CallRefused, CodeDestinationBlocked)
			if !strings.Contains(callErr.Message, blockedPortText) {
				t.Fatalf("mensagem sem a porta: %q", callErr.Message)
			}
		})
	}
}

func TestSendCabecalhoDaRespostaAcimaDoTetoFicaSemResposta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.Header().Set("X-Enorme", strings.Repeat("a", maxHeaderBytes+1024))
		w.WriteHeader(http.StatusOK)
	}))
	t.Cleanup(server.Close)

	err := sendTo(context.Background(), allowed(server, &fakeSecrets{}), requestTo(server.URL), "POST", "/")

	requireCallError(t, err, core.CallUnanswered, CodeNoResponse)
}

func TestNewLimitaOCabecalhoEAEsperaDaResposta(t *testing.T) {
	transport, _ := New(&fakeSecrets{}, Options{}).http.Client.Transport.(*http.Transport)

	if transport == nil || transport.MaxResponseHeaderBytes != 64*1024 || transport.ResponseHeaderTimeout != 20*time.Second || transport.Proxy != nil {
		t.Fatalf("transporte %+v", transport)
	}
}

func TestSendListaDeDestinosInternosLiberaSoOHostPortaListado(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(http.StatusOK) }))
	t.Cleanup(server.Close)
	_, port, _ := net.SplitHostPort(server.Listener.Addr().String())
	client := New(&fakeSecrets{}, Options{PrivateAllowlist: []string{"LOCALHOST:" + port}})

	allowedErr := sendTo(context.Background(), client, requestTo("http://localhost:"+port), "GET", "/")
	otherErr := sendTo(context.Background(), client, requestTo("http://127.0.0.1:"+port), "GET", "/")

	if allowedErr != nil {
		t.Fatalf("destino liberado recusado: %v", allowedErr)
	}
	requireCallError(t, otherErr, core.CallRefused, CodeDestinationBlocked)
}

func TestSendDestinoForaDoArNaoEnviou(t *testing.T) {
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("listen: %v", err)
	}
	address := listener.Addr().String()
	if err := listener.Close(); err != nil {
		t.Fatalf("close: %v", err)
	}
	client := New(&fakeSecrets{}, Options{PrivateAllowlist: []string{address}})

	err = sendTo(context.Background(), client, requestTo("http://"+address), "POST", "/")

	requireCallError(t, err, core.CallNotSent, CodeUnreachable)
}

func TestSendRespostaPerdidaDepoisDeEnviarFicaSemResposta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		conn, _, err := http.NewResponseController(w).Hijack()
		if err == nil {
			_ = conn.Close()
		}
	}))
	t.Cleanup(server.Close)
	request := requestTo(server.URL + "?token=segredo-na-query")

	err := sendTo(context.Background(), allowed(server, &fakeSecrets{}), request, "POST", "/pedidos")

	requireCallError(t, err, core.CallUnanswered, CodeNoResponse)
	if strings.Contains(err.Error(), "segredo-na-query") {
		t.Fatalf("o endereço com a query foi para o erro: %v", err)
	}
}

func TestSendPrazoVencidoDepoisDeEnviarFicaSemResposta(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		<-r.Context().Done()
	}))
	t.Cleanup(server.Close)
	ctx, cancel := context.WithTimeout(context.Background(), 200*time.Millisecond)
	defer cancel()

	err := sendTo(ctx, allowed(server, &fakeSecrets{}), requestTo(server.URL), "POST", "/lento")

	requireCallError(t, err, core.CallUnanswered, CodeNoResponse)
}

func TestSendTrataOSegredoDaConexao(t *testing.T) {
	cases := []struct {
		name    string
		secrets *fakeSecrets
		outcome core.CallOutcome
		code    string
	}{
		{name: "segredo ausente", secrets: &fakeSecrets{}, outcome: core.CallRefused, code: CodeSecretMissing},
		{name: "Secrets Manager fora do ar", secrets: &fakeSecrets{err: errors.New("indisponível")}, outcome: core.CallNotSent, code: CodeSecretUnavailable},
		{name: "segredo com quebra de linha", secrets: &fakeSecrets{value: "a\r\nX-Injetado: 1", found: true}, outcome: core.CallRefused, code: CodeInvalidConnection},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			request := requestTo("https://api.exemplo.com")
			request.Connection.AuthHeader = "Authorization"
			request.Connection.SecretConfigured = true

			err := sendTo(context.Background(), New(tc.secrets, Options{}), request, "GET", "/")

			requireCallError(t, err, tc.outcome, tc.code)
		})
	}
}

// WHY: o destino é de terceiro; o trace da atividade não pode sair nele.
func TestSendNaoEnviaContextoDeTraceAoDestino(t *testing.T) {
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

	err = sendTo(ctx, allowed(server, &fakeSecrets{}), requestTo(server.URL), "GET", "/pedidos")

	if err != nil {
		t.Fatalf("Send: %v", err)
	}
	headers := <-received
	for _, name := range []string{"Traceparent", "Tracestate", "Baggage"} {
		if value := headers.Get(name); value != "" {
			t.Fatalf("o destino recebeu %s: %q", name, value)
		}
	}
}

func TestSendNaoMandaAEffectKeyCruaAoDestino(t *testing.T) {
	var headers http.Header
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		headers = r.Header.Clone()
		w.WriteHeader(http.StatusOK)
	}))
	t.Cleanup(server.Close)
	request := requestTo(server.URL)
	request.Connection.IdempotencyHeader = "Idempotency-Key"

	err := sendTo(context.Background(), allowed(server, &fakeSecrets{}), request, "POST", "/")

	if err != nil {
		t.Fatalf("Send: %v", err)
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
