package process

import (
	"context"
	"net/http"
	"net/http/httptest"
	"sync/atomic"
	"testing"

	"apps/backend/activity-worker/internal/core"
)

func processServer(t *testing.T, status int, body string) *httptest.Server {
	t.Helper()
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/oauth2/token" {
			if r.FormValue("scope") != readScope || r.FormValue("grant_type") != "client_credentials" {
				w.WriteHeader(http.StatusBadRequest)
				return
			}
			w.Header().Set("Content-Type", "application/json")
			_, _ = w.Write([]byte(`{"access_token":"maquina","token_type":"Bearer","expires_in":3600}`))
			return
		}
		if r.Header.Get("Authorization") != "Bearer maquina" || r.URL.EscapedPath() != "/v1/workspaces/w1/connections/c%201" {
			w.WriteHeader(http.StatusForbidden)
			return
		}
		w.WriteHeader(status)
		_, _ = w.Write([]byte(body))
	}))
	t.Cleanup(server.Close)
	return server
}

func clientFor(server *httptest.Server) *Client {
	return New(Config{BaseURL: server.URL + "/", TokenURL: server.URL + "/oauth2/token", ClientID: "worker", ClientSecret: "s"})
}

func TestConnectionLeComOTokenDeMaquina(t *testing.T) {
	server := processServer(t, http.StatusOK, `{"connectionId":"c 1","type":"http","destination":"https://api.example.com","capacity":3,"ratePerMinute":10,"authHeader":"X-Token","secretConfigured":true}`)

	connection, found, err := clientFor(server).Connection(context.Background(), "w1", "c 1")

	want := core.Connection{ID: "c 1", Type: core.ConnectionHTTP, Destination: "https://api.example.com", Capacity: 3, RatePerMinute: 10, AuthHeader: "X-Token", SecretConfigured: true}
	if err != nil || !found || connection.ID != want.ID || connection.Destination != want.Destination ||
		connection.Capacity != want.Capacity || connection.RatePerMinute != want.RatePerMinute ||
		connection.Type != want.Type || connection.AuthHeader != want.AuthHeader || !connection.SecretConfigured {
		t.Fatalf("connection = %+v, %v, %v", connection, found, err)
	}
}

func TestConnectionDeOutroWorkspaceNaoExiste(t *testing.T) {
	server := processServer(t, http.StatusNotFound, `{}`)

	_, found, err := clientFor(server).Connection(context.Background(), "w1", "c 1")

	if found || err != nil {
		t.Fatalf("%v, %v", found, err)
	}
}

func TestConnectionFalhas(t *testing.T) {
	cases := map[string]struct {
		status int
		body   string
		id     string
	}{
		"recusado":    {http.StatusForbidden, `{}`, "c 1"},
		"corpo ruim":  {http.StatusOK, `{`, "c 1"},
		"id de pasta": {http.StatusOK, `{}`, ".."},
		"id vazio":    {http.StatusOK, `{}`, ""},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			server := processServer(t, c.status, c.body)

			if _, found, err := clientFor(server).Connection(context.Background(), "w1", c.id); found || err == nil {
				t.Fatalf("%v, %v", found, err)
			}
		})
	}
}

func TestConnectionProcessForaDoAr(t *testing.T) {
	server := processServer(t, http.StatusOK, `{}`)
	client := clientFor(server)
	server.Close()

	if _, _, err := client.Connection(context.Background(), "w1", "c1"); err == nil {
		t.Fatal("sem erro")
	}
}

func TestConnectionNaoLevaOTokenAOutroServidor(t *testing.T) {
	var leaked atomic.Bool
	other := httptest.NewServer(http.HandlerFunc(func(http.ResponseWriter, *http.Request) { leaked.Store(true) }))
	t.Cleanup(other.Close)
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/oauth2/token" {
			w.Header().Set("Content-Type", "application/json")
			_, _ = w.Write([]byte(`{"access_token":"maquina","token_type":"Bearer","expires_in":3600}`))
			return
		}
		http.Redirect(w, r, other.URL, http.StatusFound)
	}))
	t.Cleanup(server.Close)

	_, found, err := clientFor(server).Connection(context.Background(), "w1", "c1")

	if err == nil || found || leaked.Load() {
		t.Fatalf("err = %v, found = %v, seguiu = %v", err, found, leaked.Load())
	}
}
