package access

import (
	"context"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"testing"

	"apps/services/backoffice-bff/internal/core"
)

type relayedRequest struct {
	method        string
	path          string
	query         string
	authorization string
	contentType   string
	body          string
}

func relayStub(t *testing.T, status int, body string) (*httptest.Server, *relayedRequest) {
	t.Helper()
	seen := &relayedRequest{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		received, _ := io.ReadAll(r.Body)
		*seen = relayedRequest{
			method:        r.Method,
			path:          r.URL.Path,
			query:         r.URL.RawQuery,
			authorization: r.Header.Get("Authorization"),
			contentType:   r.Header.Get("Content-Type"),
			body:          string(received),
		}
		w.Header().Set("content-type", "application/json")
		w.WriteHeader(status)
		_, _ = w.Write([]byte(body))
	}))
	t.Cleanup(server.Close)
	return server, seen
}

func TestRelayLevaAChamadaComOBearerEDevolveARespostaComoVeio(t *testing.T) {
	server, seen := relayStub(t, http.StatusCreated, `{"id":"w-1"}`)
	call := Call{Method: http.MethodPost, Path: "/workspaces", Query: "a=1", Body: []byte(`{"name":"Vendas"}`)}

	reply, err := NewClient(server.URL, server.Client()).Relay(context.Background(), "token-da-ana", call)

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if reply.Status != http.StatusCreated || string(reply.Body) != `{"id":"w-1"}` || reply.ContentType != "application/json" {
		t.Fatalf("resposta inesperada: %+v", reply)
	}
	want := relayedRequest{
		method: http.MethodPost, path: "/workspaces", query: "a=1",
		authorization: "Bearer token-da-ana", contentType: "application/json", body: `{"name":"Vendas"}`,
	}
	if *seen != want {
		t.Fatalf("chamada esperada %+v, feita %+v", want, *seen)
	}
}

func TestRelaySemCorpoNaoDeclaraTipoDeConteudo(t *testing.T) {
	server, seen := relayStub(t, http.StatusNoContent, "")

	reply, err := NewClient(server.URL, server.Client()).Relay(
		context.Background(), "token", Call{Method: http.MethodDelete, Path: "/workspaces/w-1/members/p-1"})

	if err != nil || reply.Status != http.StatusNoContent || len(reply.Body) != 0 {
		t.Fatalf("resposta inesperada: %+v, erro %v", reply, err)
	}
	if seen.contentType != "" || seen.query != "" {
		t.Fatalf("chamada sem corpo nem query não deveria declará-los: %+v", *seen)
	}
}

func TestRelayRepassaOErroDoAccessComoResposta(t *testing.T) {
	server, _ := relayStub(t, http.StatusForbidden, `{"error":{"code":"forbidden"}}`)

	reply, err := NewClient(server.URL, server.Client()).Relay(
		context.Background(), "token", Call{Method: http.MethodGet, Path: "/workspaces/w-1"})

	if err != nil || reply.Status != http.StatusForbidden || string(reply.Body) != `{"error":{"code":"forbidden"}}` {
		t.Fatalf("esperava o 403 repassado, recebido %+v, erro %v", reply, err)
	}
}

func TestRelayTrataARecusaDoTokenComoSessaoNaoAutenticada(t *testing.T) {
	server, _ := relayStub(t, http.StatusUnauthorized, "")

	_, err := NewClient(server.URL, server.Client()).Relay(
		context.Background(), "vencido", Call{Method: http.MethodGet, Path: "/workspaces"})

	if !errors.Is(err, core.ErrUnauthenticated) {
		t.Fatalf("esperava sessão não autenticada, recebido %v", err)
	}
}

func TestRelaySemAccessTokenNaoChamaAAPI(t *testing.T) {
	server, seen := relayStub(t, http.StatusOK, "[]")

	_, err := NewClient(server.URL, server.Client()).Relay(
		context.Background(), "", Call{Method: http.MethodGet, Path: "/workspaces"})

	if !errors.Is(err, core.ErrUnauthenticated) || seen.method != "" {
		t.Fatalf("esperava recusa sem chamada: erro %v, chamada %+v", err, *seen)
	}
}

func TestRelayFalha(t *testing.T) {
	t.Run("access fora do ar", func(t *testing.T) {
		server, _ := relayStub(t, http.StatusOK, "")
		server.Close()

		_, err := NewClient(server.URL, server.Client()).Relay(
			context.Background(), "token", Call{Method: http.MethodGet, Path: "/workspaces"})

		if err == nil || errors.Is(err, core.ErrUnauthenticated) {
			t.Fatalf("esperava falha de rede, recebido %v", err)
		}
	})

	t.Run("método inválido", func(t *testing.T) {
		_, err := NewClient("http://access.invalid", http.DefaultClient).Relay(
			context.Background(), "token", Call{Method: "MÉTODO INVÁLIDO", Path: "/workspaces"})

		if err == nil {
			t.Fatal("esperava falha ao montar a chamada")
		}
	})
}
