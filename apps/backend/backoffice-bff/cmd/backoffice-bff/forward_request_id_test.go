package main

import (
	"context"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestForwardingRequestIDRepassaORequestIDDoContexto(t *testing.T) {
	cases := []struct {
		name string
		ctx  context.Context
		want string
	}{
		{name: "com requestId", ctx: withRequestID(context.Background(), "req-9"), want: "req-9"},
		{name: "sem requestId", ctx: context.Background(), want: ""},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			var received string
			server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				received = r.Header.Get(requestIDHeader)
			}))
			t.Cleanup(server.Close)

			client := forwardingRequestID(&http.Client{Timeout: time.Second})
			request, err := http.NewRequestWithContext(tc.ctx, http.MethodGet, server.URL, nil)
			if err != nil {
				t.Fatal(err)
			}
			response, err := client.Do(request)
			if err != nil {
				t.Fatal(err)
			}
			response.Body.Close()

			if received != tc.want {
				t.Fatalf("X-Request-Id esperado %q, recebido %q", tc.want, received)
			}
			if request.Header.Get(requestIDHeader) != "" {
				t.Fatal("a requisição original não deveria ser alterada")
			}
		})
	}
}

func TestForwardingRequestIDMantemOPrazoEOTransporteDoCliente(t *testing.T) {
	base := &http.Client{Timeout: 3 * time.Second, Transport: http.DefaultTransport}
	client := forwardingRequestID(base)

	if client.Timeout != base.Timeout {
		t.Fatalf("prazo esperado %s, recebido %s", base.Timeout, client.Timeout)
	}
	transport, ok := client.Transport.(requestIDTransport)
	if !ok || transport.next != http.DefaultTransport {
		t.Fatalf("o transporte deveria envolver o do cliente: %#v", client.Transport)
	}
	if base.Transport != http.DefaultTransport {
		t.Fatal("o cliente recebido não deveria ser alterado")
	}
}
