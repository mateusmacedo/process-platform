package main

import (
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/relay"
)

var agentRoutePatterns = []string{
	"GET /access/agent-profiles",
	"GET /access/workspaces/{workspaceId}/agents",
	"POST /access/workspaces/{workspaceId}/agents",
	"GET /access/workspaces/{workspaceId}/agents/{agentId}",
	"PUT /access/workspaces/{workspaceId}/agents/{agentId}",
	"GET /access/workspaces/{workspaceId}/agent-operators",
	"PUT /access/workspaces/{workspaceId}/agent-operators",
}

func TestAccessRoutesRepassamOCadastroDeAgentesComOBearer(t *testing.T) {
	for _, pattern := range agentRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			header := jsonHeader()
			header.Set("ETag", `"2"`)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK, Header: header, Body: []byte(`{"items":[]}`)}}
			request := httptest.NewRequest(method, path, strings.NewReader(`{}`))
			request.Header.Set("Content-Type", "application/json")
			request.Header.Set("If-Match", `"1"`)

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != http.StatusOK || string(body) != `{"items":[]}` || response.Header.Get("ETag") != `"2"` {
				t.Fatalf("resposta inesperada: %d %s %v", response.StatusCode, body, response.Header)
			}
			if len(service.calls) != 1 {
				t.Fatalf("esperava uma chamada ao access, feitas %d", len(service.calls))
			}
			call := service.calls[0]
			if call.Method != method || call.Path != strings.TrimPrefix(path, accessPrefix) ||
				call.Header.Get("If-Match") != `"1"` || service.tokens[0] != "token-da-ana" {
				t.Fatalf("chamada inesperada: %+v com %v", call, service.tokens)
			}
		})
	}
}

func TestAccessRoutesRecusamGravarAgenteVindoDeOutroSite(t *testing.T) {
	for _, pattern := range agentRoutePatterns {
		if strings.HasPrefix(pattern, http.MethodGet+" ") {
			continue
		}
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
			request := signedIn(httptest.NewRequest(method, path, strings.NewReader(`{}`)))
			request.Header.Set("Origin", "https://outro.example")

			response := relayThrough(service, &stubProvider{}, request)

			if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
				t.Fatalf("esperava 403 sem chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
			}
		})
	}
}

func TestAccessRoutesRepassamARecusaDeRemoverASupervisoraComoVeio(t *testing.T) {
	refusal := `{"error":{"code":"supervisor_in_use","message":"A pessoa supervisiona: Triagem de Compras"}}`
	service := &stubRelay{reply: relay.Reply{Status: http.StatusConflict, Header: jsonHeader(), Body: []byte(refusal)}}
	request := httptest.NewRequest(http.MethodDelete, "/access/workspaces/w-1/members/p-1", nil)

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusConflict || string(body) != refusal {
		t.Fatalf("esperava o 409 do access como veio: %d %s", response.StatusCode, body)
	}
}
