package changes

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
)

type received struct {
	path          string
	rawPath       string
	query         string
	authorization string
	accept        string
}

func fakeOwner(t *testing.T, status int, body string) (*Client, *received) {
	t.Helper()
	got := &received{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		got.path = r.URL.Path
		got.rawPath = r.URL.EscapedPath()
		got.query = r.URL.RawQuery
		got.authorization = r.Header.Get("Authorization")
		got.accept = r.Header.Get("Accept")
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(status)
		_, _ = w.Write([]byte(body))
	}))
	t.Cleanup(server.Close)
	return NewClient(server.URL+"/", server.Client()), got
}

const pageWithItems = `{
  "items": [
    {"resource": {"type": "card", "id": "c-1", "revision": 7},
     "scope": {"boardId": "b-1", "cardId": "c-1"},
     "type": "card.moved", "occurredAt": "2026-12-15T10:00:00Z"},
    {"resource": {"type": "task", "id": "t-1", "revision": 2},
     "scope": {"cardId": "c-1", "runId": "r-1", "taskId": "t-1"}}
  ],
  "cursor": "cur-2",
  "hasMore": true
}`

func TestChangesAfterLeAPaginaDoDonoComOBearer(t *testing.T) {
	client, got := fakeOwner(t, http.StatusOK, pageWithItems)

	page, err := client.ChangesAfter(context.Background(), "token-da-ana", "ws-1", "cur/1 +")

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if got.path != "/v1/workspaces/ws-1/changes" || got.query != "after=cur%2F1+%2B" {
		t.Fatalf("consulta inesperada: %s?%s", got.path, got.query)
	}
	if got.authorization != "Bearer token-da-ana" || got.accept != "application/json" {
		t.Fatalf("cabeçalhos inesperados: %+v", got)
	}
	want := []core.Change{
		{Resource: core.ChangedResource{Type: "card", ID: "c-1", Revision: 7}, Scope: core.ChangeScope{BoardID: "b-1", CardID: "c-1"}},
		{Resource: core.ChangedResource{Type: "task", ID: "t-1", Revision: 2}, Scope: core.ChangeScope{CardID: "c-1", RunID: "r-1", TaskID: "t-1"}},
	}
	if len(page.Changes) != 2 || page.Changes[0] != want[0] || page.Changes[1] != want[1] {
		t.Fatalf("mudanças inesperadas: %+v", page.Changes)
	}
	if page.Cursor != "cur-2" || !page.HasMore {
		t.Fatalf("cursor ou hasMore inesperados: %+v", page)
	}
}

func TestChangesAfterSemCursorPedeOFimDoRegistro(t *testing.T) {
	client, got := fakeOwner(t, http.StatusOK, `{"items":[],"cursor":"fim","hasMore":false}`)

	page, err := client.ChangesAfter(context.Background(), "token-da-ana", "ws~1", "")

	if err != nil || page.Cursor != "fim" || len(page.Changes) != 0 {
		t.Fatalf("página inesperada: %+v, %v", page, err)
	}
	if got.query != "" || got.rawPath != "/v1/workspaces/ws~1/changes" {
		t.Fatalf("sem cursor, a consulta vai sem after: %s?%s", got.rawPath, got.query)
	}
}

func TestChangesAfterTraduzAsRecusasDoDono(t *testing.T) {
	cases := []struct {
		label  string
		status int
		body   string
		want   error
	}{
		{"token vencido", http.StatusUnauthorized, `{}`, core.ErrUnauthenticated},
		{"sem permissão de leitura", http.StatusForbidden, `{"error":{"code":"forbidden"}}`, core.ErrChangesForbidden},
		{"cursor vencido", http.StatusGone, `{"error":{"code":"changes_cursor_expired","message":"x"}}`, core.ErrChangesCursorExpired},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			client, _ := fakeOwner(t, test.status, test.body)

			_, err := client.ChangesAfter(context.Background(), "token-da-ana", "ws-1", "cur-1")

			if !errors.Is(err, test.want) {
				t.Fatalf("esperado %v, recebido %v", test.want, err)
			}
		})
	}
}

func TestChangesAfterTrataComoFalhaORestoDasRespostas(t *testing.T) {
	cases := []struct {
		label  string
		status int
		body   string
	}{
		{"410 de outro motivo", http.StatusGone, `{"error":{"code":"gone"}}`},
		{"410 sem corpo legível", http.StatusGone, `<html>`},
		{"erro do dono", http.StatusInternalServerError, `{"error":{"code":"internal"}}`},
		{"corpo que não é JSON", http.StatusOK, `<html>`},
		{"página sem cursor", http.StatusOK, `{"items":[],"hasMore":false}`},
		{"página maior que o teto", http.StatusOK, `{"items":[],"cursor":"` + strings.Repeat("x", maxPageBytes) + `"}`},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			client, _ := fakeOwner(t, test.status, test.body)

			_, err := client.ChangesAfter(context.Background(), "token-da-ana", "ws-1", "cur-1")

			if err == nil || errors.Is(err, core.ErrChangesCursorExpired) || errors.Is(err, core.ErrUnauthenticated) {
				t.Fatalf("esperava falha comum, recebido %v", err)
			}
		})
	}
}

func TestChangesAfterFalhaQuandoODonoNaoResponde(t *testing.T) {
	server := httptest.NewServer(http.NotFoundHandler())
	client := NewClient(server.URL, server.Client())
	server.Close()

	_, err := client.ChangesAfter(context.Background(), "token-da-ana", "ws-1", "")

	if err == nil {
		t.Fatal("esperava falha com o dono fora do ar")
	}
}

func TestChangesAfterFalhaComEnderecoInvalido(t *testing.T) {
	client := NewClient("http://dono\x7f", http.DefaultClient)

	_, err := client.ChangesAfter(context.Background(), "token-da-ana", "ws-1", "")

	if err == nil {
		t.Fatal("esperava falha ao montar a consulta")
	}
}
