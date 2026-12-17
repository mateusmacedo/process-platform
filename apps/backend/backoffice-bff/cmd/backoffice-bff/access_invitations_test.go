package main

import (
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/relay"
)

const invitationBody = `{"email":"nova@example.com","name":"Nova","roleId":"r-1"}`

func TestAccessRoutesRepassamOConviteComOBearer(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusCreated, Header: jsonHeader(), Body: []byte(`{"personId":"p-9","status":"pending"}`)}}
	request := httptest.NewRequest(http.MethodPost, "/access/workspaces/w-1/invitations", strings.NewReader(invitationBody))

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusCreated || string(body) != `{"personId":"p-9","status":"pending"}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if len(service.calls) != 1 || service.calls[0].Method != http.MethodPost || service.calls[0].Path != "/workspaces/w-1/invitations" ||
		service.tokens[0] != "token-da-ana" {
		t.Fatalf("esperava POST /workspaces/w-1/invitations com token-da-ana, feita %+v com %v", service.calls, service.tokens)
	}
}

func TestAccessRoutesRepassamOsErrosDoConviteComoVieram(t *testing.T) {
	cases := map[string]int{
		"already_member":       http.StatusConflict,
		"identity_exists":      http.StatusConflict,
		"person_inactive":      http.StatusForbidden,
		"invalid_input":        http.StatusBadRequest,
		"identity_unavailable": http.StatusServiceUnavailable,
	}
	for code, status := range cases {
		t.Run(code, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: status, Header: jsonHeader(), Body: []byte(`{"error":{"code":"` + code + `"}}`)}}
			request := httptest.NewRequest(http.MethodPost, "/access/workspaces/w-1/invitations", strings.NewReader(invitationBody))

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			if response.StatusCode != status || errorCode(t, response) != code {
				t.Fatalf("esperava %d %s do access, recebido %d", status, code, response.StatusCode)
			}
		})
	}
}

func TestAccessRoutesRecusamConvidarVindoDeOutroSite(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusCreated}}
	request := signedIn(httptest.NewRequest(http.MethodPost, "/access/workspaces/w-1/invitations", strings.NewReader(invitationBody)))
	request.Header.Set("Origin", "https://outro.example")

	response := relayThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
		t.Fatalf("esperava 403 sem chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
	}
}
