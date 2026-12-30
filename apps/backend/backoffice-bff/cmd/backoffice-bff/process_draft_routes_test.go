package main

import (
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/relay"
)

const exampleSetProcess = "/panel-api/v1/workspaces/ws-1/processes/p-1"

type draftRouteCase struct {
	method      string
	path        string
	requestBody string
	key         string
	ifMatch     string
	status      int
	replyETag   string
}

func TestProcessRoutesLevamOsConjuntosDeExemploEAsRevisoesDoRascunho(t *testing.T) {
	cases := map[string]draftRouteCase{
		"lista dos conjuntos":    {method: http.MethodGet, path: "/sample-sets", status: http.StatusOK},
		"leitura do conjunto":    {method: http.MethodGet, path: "/sample-sets/s-1", status: http.StatusOK, replyETag: `"2"`},
		"criação do conjunto":    {method: http.MethodPost, path: "/sample-sets", requestBody: `{"name":"Exemplo"}`, key: "chave-1", status: http.StatusCreated, replyETag: `"1"`},
		"troca do conjunto":      {method: http.MethodPut, path: "/sample-sets/s-1", requestBody: `{"name":"Exemplo"}`, key: "chave-2", ifMatch: `"2"`, status: http.StatusOK, replyETag: `"3"`},
		"remoção do conjunto":    {method: http.MethodDelete, path: "/sample-sets/s-1", key: "chave-3", ifMatch: `"3"`, status: http.StatusNoContent},
		"leitura da revisão":     {method: http.MethodGet, path: "/draft/revisions/4", status: http.StatusOK},
		"volta a uma revisão":    {method: http.MethodPost, path: "/draft/revisions/4/restore", key: "chave-4", ifMatch: `"7"`, status: http.StatusOK, replyETag: `"8"`},
		"recusa da pré-condição": {method: http.MethodPost, path: "/draft/revisions/4/restore", key: "chave-5", ifMatch: `"6"`, status: http.StatusPreconditionFailed, replyETag: `"7"`},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			assertDraftRouteRelayed(t, test)
		})
	}
}

func assertDraftRouteRelayed(t *testing.T, test draftRouteCase) {
	t.Helper()
	replyHeader := http.Header{}
	if test.replyETag != "" {
		replyHeader.Set("ETag", test.replyETag)
	}
	service, received := fakeProcess(t, test.status, replyHeader, nil)

	response := serveThrough(processRoutesFor(service.URL, service.Client()), &stubRelay{reply: relay.Reply{}}, &stubProvider{}, draftRouteRequest(test))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != test.status {
		t.Fatalf("esperava %d, veio %d %s", test.status, response.StatusCode, body)
	}
	if received.path != strings.TrimPrefix(exampleSetProcess+test.path, panelAPIPrefix) || string(received.body) != test.requestBody {
		t.Fatalf("o process deveria receber o caminho sem o prefixo e o corpo: %q %s", received.path, received.body)
	}
	if received.header.Get("Idempotency-Key") != test.key || received.header.Get("If-Match") != test.ifMatch {
		t.Fatalf("a chave e a revisão não chegaram: %v", received.header)
	}
	if response.Header.Get("ETag") != test.replyETag {
		t.Fatalf("o ETag não voltou: %v", response.Header)
	}
}

func draftRouteRequest(test draftRouteCase) *http.Request {
	request := writingFromPanel(httptest.NewRequest(test.method, exampleSetProcess+test.path, strings.NewReader(test.requestBody)))
	request.Header.Set("Content-Type", "application/json")
	if test.key != "" {
		request.Header.Set("Idempotency-Key", test.key)
	}
	if test.ifMatch != "" {
		request.Header.Set("If-Match", test.ifMatch)
	}
	return request
}
