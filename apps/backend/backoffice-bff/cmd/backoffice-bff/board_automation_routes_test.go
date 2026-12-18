package main

import (
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/relay"
)

func TestBoardRoutesCriamAutomacaoComChaveERetornamLocationNoPainel(t *testing.T) {
	replyHeader := http.Header{"Content-Type": {"application/json"}, "ETag": {`"1"`}}
	replyHeader.Set("Location", "/v1/workspaces/ws-1/boards/board-1/automations/aut-1")
	board, received := fakeBoard(t, http.StatusCreated, replyHeader, []byte(`{"id":"aut-1","revision":1}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/boards/board-1/automations", strings.NewReader(`{"name":"Mover"}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-aut-1")

	response := serveThrough(boardRoutesFor(board.URL, board.Client()), &stubRelay{}, &stubProvider{}, request)

	if received.header.Get("Idempotency-Key") != "chave-aut-1" {
		t.Fatalf("a chave de idempotência deveria chegar ao board: %v", received.header)
	}
	if response.StatusCode != http.StatusCreated {
		t.Fatalf("esperava 201, recebido %d", response.StatusCode)
	}
	if got := response.Header.Get("Location"); got != "/panel-api/v1/workspaces/ws-1/boards/board-1/automations/aut-1" {
		t.Fatalf("o Location deveria apontar para a rota do painel, recebido %q", got)
	}
	if got := response.Header.Get("ETag"); got != `"1"` {
		t.Fatalf("o ETag deveria voltar ao painel, recebido %q", got)
	}
}

func TestBoardRoutesAlteraAutomacaoComIfMatchEEcoaETag(t *testing.T) {
	replyHeader := http.Header{"Content-Type": {"application/json"}, "ETag": {`"4"`}}
	board, received := fakeBoard(t, http.StatusOK, replyHeader, []byte(`{"id":"aut-1","revision":4}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPatch,
		"/panel-api/v1/workspaces/ws-1/boards/board-1/automations/aut-1", strings.NewReader(`{"enabled":false}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("If-Match", `"3"`)

	response := serveThrough(boardRoutesFor(board.URL, board.Client()), &stubRelay{}, &stubProvider{}, request)

	if received.header.Get("If-Match") != `"3"` {
		t.Fatalf("o If-Match deveria chegar ao board: %v", received.header)
	}
	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusOK || response.Header.Get("ETag") != `"4"` || string(body) != `{"id":"aut-1","revision":4}` {
		t.Fatalf("resposta inesperada: %d, ETag %q, corpo %s", response.StatusCode, response.Header.Get("ETag"), body)
	}
}

func TestBoardRoutesRepassamAutomacaoPorMetodoECaminho(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/automation-templates"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards/board-1/automations"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards/board-1/automations/aut-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards/board-1/automations/aut-1/executions?cursor=abc"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/boards/board-1/automations/aut-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/boards/board-1/automations/aut-1/test-runs"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
			request := writingFromPanel(httptest.NewRequest(test.method, test.path, nil))

			response := boardThrough(service, request)

			if len(service.calls) != 1 || service.calls[0].Method != test.method {
				t.Fatalf("a rota deveria chegar ao board uma vez com o método %s: %+v (status %d)", test.method, service.calls, response.StatusCode)
			}
		})
	}
}

func TestBoardRoutesNaoExpoeMetodoDeAutomacaoForaDoContrato(t *testing.T) {
	service := &stubRelay{}
	request := writingFromPanel(httptest.NewRequest(http.MethodPut,
		"/panel-api/v1/workspaces/ws-1/boards/board-1/automations/aut-1", nil))

	response := boardThrough(service, request)

	if response.StatusCode != http.StatusNotFound || len(service.calls) != 0 {
		t.Fatalf("PUT em automação não está no contrato: esperava 404 sem chamada, recebido %d", response.StatusCode)
	}
}
