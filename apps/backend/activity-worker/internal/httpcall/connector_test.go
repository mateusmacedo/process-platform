package httpcall

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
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

// allowedClient libera só o servidor do teste.
func allowedClient(server *httptest.Server, secretReader outbound.SecretReader) *outbound.Client {
	return outbound.New(secretReader, outbound.Options{PrivateAllowlist: []string{server.Listener.Addr().String()}})
}

func allowed(server *httptest.Server, secretReader outbound.SecretReader) *Connector {
	return New(allowedClient(server, secretReader))
}

func guarded(secretReader outbound.SecretReader) *outbound.Client {
	return outbound.New(secretReader, outbound.Options{})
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
		"identificação": outbound.UserAgent,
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
		{status: http.StatusNotFound, outcome: core.CallRefused, code: outbound.CodeClientError},
		{status: http.StatusTooManyRequests, outcome: core.CallNotSent, code: outbound.CodeThrottled},
		{status: http.StatusServiceUnavailable, outcome: core.CallUnanswered, code: outbound.CodeServerError},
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

func TestExecuteRecusaEntradaEConexaoInvalidas(t *testing.T) {
	cases := []struct {
		name        string
		destination string
		input       map[string]any
		authHeader  string
		code        string
	}{
		{name: "método fora da lista", destination: "https://api.exemplo.com", input: map[string]any{"method": "TRACE", "path": "/"}, code: outbound.CodeInvalidInput},
		{name: "caminho com outro host", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "https://interno/x"}, code: outbound.CodeInvalidInput},
		{name: "caminho com host relativo", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "//interno/x"}, code: outbound.CodeInvalidInput},
		{name: "caminho sem barra", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "pedidos"}, code: outbound.CodeInvalidInput},
		{name: "caminho que sobe de pasta", destination: "https://api.exemplo.com/base", input: map[string]any{"method": "GET", "path": "/a/../../admin"}, code: outbound.CodeInvalidInput},
		{name: "caminho com fragmento", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/a#b"}, code: outbound.CodeInvalidInput},
		{name: "caminho que não é URL", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/%zz"}, code: outbound.CodeInvalidInput},
		{name: "destino de outro esquema", destination: "ftp://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/"}, code: outbound.CodeInvalidDestination},
		{name: "destino sem host", destination: "https://", input: map[string]any{"method": "GET", "path": "/"}, code: outbound.CodeInvalidDestination},
		{name: "destino com usuário", destination: "https://u:p@api.exemplo.com", input: map[string]any{"method": "GET", "path": "/"}, code: outbound.CodeInvalidDestination},
		{name: "cabeçalho de segredo inválido", destination: "https://api.exemplo.com", input: map[string]any{"method": "GET", "path": "/"}, authHeader: "Nome Ruim", code: outbound.CodeInvalidConnection},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			request := requestTo(tc.destination, tc.input)
			request.Connection.AuthHeader = tc.authHeader

			_, err := New(guarded(&fakeSecrets{})).Execute(context.Background(), request)

			requireCallError(t, err, core.CallRefused, tc.code)
		})
	}
}
