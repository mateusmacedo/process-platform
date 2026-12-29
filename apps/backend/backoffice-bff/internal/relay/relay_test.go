package relay

import (
	"context"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
)

const testReplyLimit = 1 << 20

type relayedRequest struct {
	method         string
	path           string
	query          string
	authorization  string
	accept         string
	contentType    string
	ifMatch        string
	ifNoneMatch    string
	idempotencyKey string
	cookie         string
	keepAlive      string
	body           string
}

func relayStub(t *testing.T, status int, body string, header http.Header) (*httptest.Server, *relayedRequest) {
	t.Helper()
	seen := &relayedRequest{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		received, _ := io.ReadAll(r.Body)
		*seen = relayedRequest{
			method:         r.Method,
			path:           r.URL.Path,
			query:          r.URL.RawQuery,
			authorization:  r.Header.Get("Authorization"),
			accept:         r.Header.Get("Accept"),
			contentType:    r.Header.Get("Content-Type"),
			ifMatch:        r.Header.Get("If-Match"),
			ifNoneMatch:    r.Header.Get("If-None-Match"),
			idempotencyKey: r.Header.Get("Idempotency-Key"),
			cookie:         r.Header.Get("Cookie"),
			keepAlive:      r.Header.Get("Keep-Alive"),
			body:           string(received),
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
		method: http.MethodPost, path: "/workspaces", query: "a=1", authorization: "Bearer token-da-ana",
		accept: "application/json", contentType: "application/json", body: `{"name":"Vendas"}`,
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

func TestRelayRepassaSoOsCabecalhosDaRevisaoEDaIdempotencia(t *testing.T) {
	server, seen := relayStub(t, http.StatusOK, `{}`, nil)
	header := http.Header{}
	header.Set("If-Match", `"3"`)
	header.Set("If-None-Match", `"2"`)
	header.Set("Idempotency-Key", "chave-1")
	header.Set("Cookie", "__Host-bff_access=segredo")
	header.Set("Authorization", "Bearer do-navegador")
	header.Set("Keep-Alive", "timeout=5")

	_, err := clientFor(server).Relay(
		context.Background(), "token", Call{Method: http.MethodPut, Path: "/boards/board-1", Header: header, Body: []byte(`{}`)})

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if seen.ifMatch != `"3"` || seen.ifNoneMatch != `"2"` || seen.idempotencyKey != "chave-1" {
		t.Fatalf("If-Match, If-None-Match e Idempotency-Key deveriam chegar ao serviço: %+v", *seen)
	}
	if seen.cookie != "" || seen.authorization != "Bearer token" || seen.keepAlive != "" {
		t.Fatalf("cookie, Authorization do navegador e cabeçalho de salto não chegam ao serviço: %+v", *seen)
	}
}

func TestRelayLevaOTipoPedidoEOTipoEnviadoPeloPainel(t *testing.T) {
	cases := map[string]struct {
		header          http.Header
		wantAccept      string
		wantContentType string
	}{
		"sem cabeçalho, vale JSON": {
			http.Header{}, "application/json", "application/json",
		},
		"download de arquivo": {
			http.Header{"Accept": {"application/octet-stream"}}, "application/octet-stream", "application/json",
		},
		"corpo de outro tipo": {
			http.Header{"Content-Type": {"application/octet-stream"}}, "application/json", "application/octet-stream",
		},
	}
	for label, test := range cases {
		t.Run(label, func(t *testing.T) {
			server, seen := relayStub(t, http.StatusOK, `{}`, nil)

			_, err := clientFor(server).Relay(context.Background(), "token",
				Call{Method: http.MethodPost, Path: "/files", Header: test.header, Body: []byte{0xff, 0x00}})

			if err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			if seen.accept != test.wantAccept || seen.contentType != test.wantContentType {
				t.Fatalf("esperava Accept %q e Content-Type %q, chegou %+v", test.wantAccept, test.wantContentType, *seen)
			}
		})
	}
}

func TestRelayDevolveOsCabecalhosDoDownloadComoVieram(t *testing.T) {
	header := http.Header{}
	header.Set("Content-Disposition", `attachment; filename="nota.pdf"`)
	header.Set("X-Content-Type-Options", "nosniff")
	header.Set("Cache-Control", "no-store")
	header.Set("Connection", "close")
	header.Set("X-Interno", "1")
	server, _ := relayStub(t, http.StatusOK, "", header)

	reply, err := clientFor(server).Relay(context.Background(), "token", Call{Method: http.MethodGet, Path: "/files/1"})

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if reply.Header.Get("Content-Disposition") != `attachment; filename="nota.pdf"` ||
		reply.Header.Get("X-Content-Type-Options") != "nosniff" || reply.Header.Get("Cache-Control") != "no-store" {
		t.Fatalf("os cabeçalhos do download deveriam voltar: %v", reply.Header)
	}
	if reply.Header.Get("Connection") != "" || reply.Header.Get("X-Interno") != "" {
		t.Fatalf("cabeçalho fora da lista não volta ao painel: %v", reply.Header)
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
		"barra invertida":                 {`/\outro.example/boards/board-1`, ""},
		"sem esquema depois do serviço":   {"{base}//outro.example/boards/board-1", ""},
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

func TestReplyDizOCodigoDoErroDoServico(t *testing.T) {
	cases := []struct {
		label  string
		status int
		body   string
		want   string
	}{
		{"corpo de erro do serviço", http.StatusConflict, `{"error":{"code":"run_closed","message":"A execução terminou"}}`, "run_closed"},
		{"corpo com campos a mais", http.StatusUnprocessableEntity, `{"error":{"code":"invalid_graph","issues":[{"node":"n"}]}}`, "invalid_graph"},
		{"resposta de sucesso", http.StatusOK, `{"error":{"code":"run_closed"}}`, ""},
		{"corpo que não é JSON", http.StatusBadGateway, `<html>`, ""},
		{"corpo sem código", http.StatusPreconditionFailed, `{"status":412}`, ""},
		{"erro que não é objeto", http.StatusBadRequest, `{"error":"run_closed"}`, ""},
		{"texto no lugar do código", http.StatusBadRequest, `{"error":{"code":"Cliente 123 não existe"}}`, ""},
		{"código acima do teto", http.StatusBadRequest, `{"error":{"code":"` + strings.Repeat("a", 65) + `"}}`, ""},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			reply := Reply{Status: test.status, Body: []byte(test.body)}

			if got := reply.ErrorCode(); got != test.want {
				t.Errorf("código %q, esperava %q", got, test.want)
			}
		})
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
