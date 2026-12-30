package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/access"
	"apps/backend/backoffice-bff/internal/relay"
)

func accessAnsweringMe(t *testing.T, body string) *access.Client {
	t.Helper()
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.Header().Set("content-type", "application/json")
		_, _ = w.Write([]byte(body))
	}))
	t.Cleanup(server.Close)
	return access.NewClient(server.URL, server.Client())
}

func TestSessionDevolveOsUltimosEspacosQueOAccessInforma(t *testing.T) {
	cases := map[string]struct{ me, want string }{
		"na ordem do access": {
			`{"id":"p-1","workspaces":[],"recentWorkspaceIds":["w-2","w-1"]}`,
			`"recentWorkspaceIds":["w-2","w-1"]`,
		},
		"sem o campo, lista vazia": {
			`{"id":"p-1","workspaces":[]}`,
			`"recentWorkspaceIds":[]`,
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			recorder := httptest.NewRecorder()

			newAuthorizedRouter(&stubProvider{profile: ana}, accessAnsweringMe(t, test.me)).
				ServeHTTP(recorder, sessionRequest())

			if recorder.Code != http.StatusOK || !strings.Contains(recorder.Body.String(), test.want) {
				t.Fatalf("esperava %s, recebido %d %s", test.want, recorder.Code, recorder.Body.String())
			}
		})
	}
}

func TestAccessRoutesRepassamOUltimoEspacoComAChave(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusNoContent}}
	request := httptest.NewRequest(http.MethodPut, "/access/me/recent-workspaces/w-2", nil)
	request.Header.Set("Idempotency-Key", "chave-1")

	response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

	if response.StatusCode != http.StatusNoContent || len(service.calls) != 1 {
		t.Fatalf("esperava 204 e uma chamada, recebido %d com %+v", response.StatusCode, service.calls)
	}
	call := service.calls[0]
	if call.Method != http.MethodPut || call.Path != "/me/recent-workspaces/w-2" ||
		call.Header.Get("Idempotency-Key") != "chave-1" {
		t.Fatalf("esperava PUT /me/recent-workspaces/w-2 com a chave, feita %+v", call)
	}
}
