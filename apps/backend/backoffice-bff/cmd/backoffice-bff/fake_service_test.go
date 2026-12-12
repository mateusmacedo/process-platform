package main

import (
	"io"
	"maps"
	"net/http"
	"net/http/httptest"
	"testing"
)

// receivedByService é o que o serviço falso recebeu do BFF.
type receivedByService struct {
	method string
	header http.Header
	path   string
	query  string
	body   []byte
}

func fakeService(t *testing.T, status int, header http.Header, body []byte) (*httptest.Server, *receivedByService) {
	t.Helper()
	received := &receivedByService{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		received.method = r.Method
		received.header = r.Header.Clone()
		received.path = r.URL.EscapedPath()
		received.query = r.URL.RawQuery
		received.body, _ = io.ReadAll(r.Body)
		maps.Copy(w.Header(), header)
		w.WriteHeader(status)
		_, _ = w.Write(body)
	}))
	t.Cleanup(server.Close)
	return server, received
}
