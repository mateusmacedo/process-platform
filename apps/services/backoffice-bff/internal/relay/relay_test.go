package relay

import (
	"context"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/services/backoffice-bff/internal/core"
)

const testReplyLimit = 1 << 20

type relayedRequest struct {
	method        string
	path          string
	query         string
	authorization string
	contentType   string
	ifMatch       string
	ifNoneMatch   string
	cookie        string
	body          string
}

func relayStub(t *testing.T, status int, body string, header http.Header) (*httptest.Server, *relayedRequest) {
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
			ifMatch:       r.Header.Get("If-Match"),
			ifNoneMatch:   r.Header.Get("If-None-Match"),
			cookie:        r.Header.Get("Cookie"),
			body:          string(received),
		}
		for name, values := range header {
			w.Header()[name] = values
		}
		w.Header().Set("content-type", "application/json")
		w.WriteHeader(status)
		_, _ = w.Write([]byte(body))
	}))
	t.Cleanup(server.Close)
	return server, seen
}

func clientFor(server *httptest.Server) *Client {
	return NewClient(server.URL, server.Client(), testReplyLimit)
}

func TestRelayLevaAChamadaComOBearerEDevolveARespostaComoVeio(t *testing.T) {
	server, seen := relayStub(t, http.StatusCreated, `{"id":"w-1"}`, nil)
	call := Call{Method: http.MethodPost, Path: "/workspaces", Query: "a=1", Body: []byte(`{"name":"Vendas"}`)}

	reply, err := clientFor(server).Relay(context.Background(), "token-da-ana", call)

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if reply.Status != http.StatusCreated || string(reply.Body) != `{"id":"w-1"}` || reply.Header.Get("Content-Type") != "application/json" {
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
	server, seen := relayStub(t, http.StatusNoContent, "", nil)

	reply, err := clientFor(server).Relay(
		context.Background(), "token", Call{Method: http.MethodDelete, Path: "/workspaces/w-1/members/p-1"})

	if err != nil || reply.Status != http.StatusNoContent || len(reply.Body) != 0 {
		t.Fatalf("resposta inesperada: %+v, erro %v", reply, err)
	}
	if seen.contentType != "" || seen.query != "" {
		t.Fatalf("chamada sem corpo nem query não deveria declará-los: %+v", *seen)
	}
}

func TestRelayRepassaSoOsCabecalhosDaConcorrenciaOtimista(t *testing.T) {
	server, seen := relayStub(t, http.StatusOK, `{}`, nil)
	header := http.Header{}
	header.Set("If-Match", `"3"`)
	header.Set("If-None-Match", `"2"`)
	header.Set("Cookie", "__Host-bff_access=segredo")

	_, err := clientFor(server).Relay(
		context.Background(), "token", Call{Method: http.MethodPut, Path: "/boards/board-1", Header: header, Body: []byte(`{}`)})

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if seen.ifMatch != `"3"` || seen.ifNoneMatch != `"2"` {
		t.Fatalf("If-Match e If-None-Match deveriam chegar ao serviço: %+v", *seen)
	}
	if seen.cookie != "" {
		t.Fatalf("o cookie do painel não pode chegar ao serviço: %q", seen.cookie)
	}
}

func TestRelayDevolveOETagEOLocationNoCaminhoDoServico(t *testing.T) {
	cases := map[string]struct {
		location string
		want     string
	}{
		"absoluto no endereço do serviço": {"{base}/boards/board-1", "/boards/board-1"},
		"caminho do serviço":              {"/boards/board-1", "/boards/board-1"},
		"outra origem":                    {"https://outro.example/boards/board-1", ""},
		"sem esquema":                     {"//outro.example/boards/board-1", ""},
		"relativo":                        {"board-1", ""},
	}
	for label, test := range cases {
		t.Run(label, func(t *testing.T) {
			header := http.Header{}
			header.Set("ETag", `"4"`)
			header.Set("Set-Cookie", "interno=1")
			server, _ := relayStub(t, http.StatusCreated, `{}`, header)
			header.Set("Location", strings.ReplaceAll(test.location, "{base}", server.URL))

			reply, err := clientFor(server).Relay(context.Background(), "token", Call{Method: http.MethodPost, Path: "/boards"})

			if err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			if reply.Header.Get("ETag") != `"4"` || reply.Header.Get("Location") != test.want {
				t.Fatalf("cabeçalhos inesperados: %v", reply.Header)
			}
			if reply.Header.Get("Set-Cookie") != "" {
				t.Fatal("cabeçalho fora da lista não pode voltar ao painel")
			}
		})
	}
}

func TestRelayRepassaOErroDoServicoComoResposta(t *testing.T) {
	server, _ := relayStub(t, http.StatusPreconditionFailed, `{"status":412}`, nil)

	reply, err := clientFor(server).Relay(
		context.Background(), "token", Call{Method: http.MethodPut, Path: "/boards/board-1"})

	if err != nil || reply.Status != http.StatusPreconditionFailed || string(reply.Body) != `{"status":412}` {
		t.Fatalf("esperava o 412 repassado, recebido %+v, erro %v", reply, err)
	}
}

func TestRelayTrataARecusaDoTokenComoSessaoNaoAutenticada(t *testing.T) {
	server, _ := relayStub(t, http.StatusUnauthorized, "", nil)

	_, err := clientFor(server).Relay(
		context.Background(), "vencido", Call{Method: http.MethodGet, Path: "/workspaces"})

	if !errors.Is(err, core.ErrUnauthenticated) {
		t.Fatalf("esperava sessão não autenticada, recebido %v", err)
	}
}

func TestRelaySemAccessTokenNaoChamaAAPI(t *testing.T) {
	server, seen := relayStub(t, http.StatusOK, "[]", nil)

	_, err := clientFor(server).Relay(
		context.Background(), "", Call{Method: http.MethodGet, Path: "/workspaces"})

	if !errors.Is(err, core.ErrUnauthenticated) || seen.method != "" {
		t.Fatalf("esperava recusa sem chamada: erro %v, chamada %+v", err, *seen)
	}
}

func TestRelayAceitaARespostaNoTeto(t *testing.T) {
	server, _ := relayStub(t, http.StatusOK, strings.Repeat("a", 8), nil)

	reply, err := NewClient(server.URL, server.Client(), 8).Relay(
		context.Background(), "token", Call{Method: http.MethodGet, Path: "/boards"})

	if err != nil || len(reply.Body) != 8 {
		t.Fatalf("esperava o corpo inteiro, recebido %d bytes, erro %v", len(reply.Body), err)
	}
}

func TestRelayFalha(t *testing.T) {
	t.Run("serviço fora do ar", func(t *testing.T) {
		server, _ := relayStub(t, http.StatusOK, "", nil)
		server.Close()

		_, err := clientFor(server).Relay(
			context.Background(), "token", Call{Method: http.MethodGet, Path: "/workspaces"})

		if err == nil || errors.Is(err, core.ErrUnauthenticated) {
			t.Fatalf("esperava falha de rede, recebido %v", err)
		}
	})

	t.Run("método inválido", func(t *testing.T) {
		_, err := NewClient("http://access.invalid", http.DefaultClient, testReplyLimit).Relay(
			context.Background(), "token", Call{Method: "MÉTODO INVÁLIDO", Path: "/workspaces"})

		if err == nil {
			t.Fatal("esperava falha ao montar a chamada")
		}
	})

	t.Run("resposta acima do teto", func(t *testing.T) {
		server, _ := relayStub(t, http.StatusOK, strings.Repeat("a", 9), nil)

		_, err := NewClient(server.URL, server.Client(), 8).Relay(
			context.Background(), "token", Call{Method: http.MethodGet, Path: "/boards"})

		if err == nil || !strings.Contains(err.Error(), "passou de 8 bytes") {
			t.Fatalf("esperava recusa da resposta grande demais, recebido %v", err)
		}
	})

	t.Run("resposta interrompida", func(t *testing.T) {
		server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
			w.Header().Set("Content-Length", "100")
			_, _ = w.Write([]byte("pela metade"))
		}))
		t.Cleanup(server.Close)

		_, err := clientFor(server).Relay(context.Background(), "token", Call{Method: http.MethodGet, Path: "/boards"})

		if err == nil || !strings.Contains(err.Error(), "ler a resposta") {
			t.Fatalf("esperava falha ao ler a resposta, recebido %v", err)
		}
	})
}
