package httpcall

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"os"
	"strconv"
	"testing"

	"apps/backend/activity-worker/internal/core"
)

func checkCallTo(destination string) core.CheckCall {
	return core.CheckCall{
		WorkspaceID: "w1",
		Target:      "/cnpj/12%2F34",
		Connection:  core.Connection{ID: "c1", Type: core.ConnectionHTTP, Destination: destination, AuthHeader: "X-Token", SecretConfigured: true},
	}
}

func TestCheckFazGetComOSegredoESemDecodificarOValor(t *testing.T) {
	var got *http.Request
	server := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) { got = r }))
	defer server.Close()

	outcome := allowed(server, &fakeSecrets{value: "s3", found: true}).Check(context.Background(), checkCallTo(server.URL+"/base"))

	if outcome.Verdict != core.VerdictAccepted {
		t.Fatalf("outcome = %+v", outcome)
	}
	if got.Method != http.MethodGet || got.URL.EscapedPath() != "/base/cnpj/12%2F34" || got.Header.Get("X-Token") != "s3" {
		t.Errorf("pedido = %s %s %q", got.Method, got.URL.EscapedPath(), got.Header.Get("X-Token"))
	}
}

func TestCheckSegueATabelaDeStatus(t *testing.T) {
	content, err := os.ReadFile("../../../../../packages/contracts/conformance/field-check-cases.json")
	if err != nil {
		t.Fatalf("ler os casos: %v", err)
	}
	var cases struct {
		Verdicts []struct {
			Status int          `json:"status"`
			Result core.Verdict `json:"result"`
		} `json:"verdicts"`
	}
	if err := json.Unmarshal(content, &cases); err != nil || len(cases.Verdicts) == 0 {
		t.Fatalf("casos inválidos: %v", err)
	}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		status, _ := strconv.Atoi(r.URL.Query().Get("s"))
		w.Header().Set("Location", "http://127.0.0.1:1/")
		w.WriteHeader(status)
	}))
	defer server.Close()
	connector := allowed(server, &fakeSecrets{value: "s3", found: true})

	for _, c := range cases.Verdicts {
		call := checkCallTo(server.URL)
		call.Target = "/x?s=" + strconv.Itoa(c.Status)

		if got := connector.Check(context.Background(), call); got.Verdict != c.Result {
			t.Errorf("status %d = %+v, quero %s", c.Status, got, c.Result)
		}
	}
}

func TestCheckRecusaDestinoInterno(t *testing.T) {
	connector := New(&fakeSecrets{value: "s3", found: true}, Options{})

	got := connector.Check(context.Background(), checkCallTo("http://127.0.0.1"))

	if got.Verdict != core.VerdictUnavailable || got.Code != core.CheckDestinationBlocked {
		t.Fatalf("outcome = %+v", got)
	}
}

func TestCheckIndisponivel(t *testing.T) {
	server := httptest.NewServer(http.NotFoundHandler())
	server.Close()
	cases := map[string]struct {
		secrets *fakeSecrets
		change  func(*core.CheckCall)
		code    string
	}{
		"segredo ausente":  {&fakeSecrets{}, func(*core.CheckCall) {}, core.CheckSecretUnavailable},
		"segredo com erro": {&fakeSecrets{err: errors.New("x")}, func(*core.CheckCall) {}, core.CheckSecretUnavailable},
		"cabeçalho":        {&fakeSecrets{}, func(c *core.CheckCall) { c.Connection.AuthHeader = "a b" }, core.CheckInvalidConnection},
		"destino":          {&fakeSecrets{}, func(c *core.CheckCall) { c.Connection.Destination = "ftp://x" }, core.CheckInvalidConnection},
		"fora do ar":       {&fakeSecrets{value: "s", found: true}, func(*core.CheckCall) {}, core.CheckCallFailed},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			call := checkCallTo(server.URL)
			c.change(&call)

			got := allowed(server, c.secrets).Check(context.Background(), call)

			if got.Verdict != core.VerdictUnavailable || got.Code != c.code {
				t.Fatalf("outcome = %+v, quero %s", got, c.code)
			}
		})
	}
}

func TestCheckPrazoEsgotado(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) { <-r.Context().Done() }))
	defer server.Close()
	ctx, cancel := context.WithCancel(context.Background())
	cancel()

	got := allowed(server, &fakeSecrets{value: "s", found: true}).Check(ctx, checkCallTo(server.URL))

	if got.Verdict != core.VerdictUnavailable || got.Code != core.CheckCallFailed {
		t.Fatalf("outcome = %+v", got)
	}
}
