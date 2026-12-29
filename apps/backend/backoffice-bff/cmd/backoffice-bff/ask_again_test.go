package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

const dropped = 0

// serverReplying responde um status por chamada, na ordem, e repete o último. O
// dropped encerra a conexão sem responder.
func serverReplying(t *testing.T, statuses ...int) (*httptest.Server, *atomic.Int32) {
	t.Helper()
	calls := &atomic.Int32{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		status := statuses[min(int(calls.Add(1)), len(statuses))-1]
		if status == dropped {
			panic(http.ErrAbortHandler)
		}
		w.WriteHeader(status)
	}))
	t.Cleanup(server.Close)
	return server, calls
}

func TestAskingAgainRepeteUmaVezALeituraSemResposta(t *testing.T) {
	cases := []struct {
		name     string
		method   string
		statuses []int
		want     int
		calls    int32
	}{
		{name: "502 e depois 200", method: http.MethodGet, statuses: []int{502, 200}, want: 200, calls: 2},
		{name: "503 e depois 200", method: http.MethodGet, statuses: []int{503, 200}, want: 200, calls: 2},
		{name: "504 e depois 200", method: http.MethodGet, statuses: []int{504, 200}, want: 200, calls: 2},
		{name: "conexão encerrada e depois 200", method: http.MethodGet, statuses: []int{dropped, 200}, want: 200, calls: 2},
		{name: "duas sem resposta", method: http.MethodGet, statuses: []int{502, 503, 200}, want: 503, calls: 2},
		{name: "200 na primeira", method: http.MethodGet, statuses: []int{200}, want: 200, calls: 1},
		{name: "401 é resposta", method: http.MethodGet, statuses: []int{401, 200}, want: 401, calls: 1},
		{name: "403 é resposta", method: http.MethodGet, statuses: []int{403, 200}, want: 403, calls: 1},
		{name: "404 é resposta", method: http.MethodGet, statuses: []int{404, 200}, want: 404, calls: 1},
		{name: "500 é resposta", method: http.MethodGet, statuses: []int{500, 200}, want: 500, calls: 1},
		{name: "escrita nunca repete", method: http.MethodPost, statuses: []int{502, 200}, want: 502, calls: 1},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			server, calls := serverReplying(t, tc.statuses...)
			client := askingAgain("access", &http.Client{Timeout: 5 * time.Second})
			request, err := http.NewRequestWithContext(t.Context(), tc.method, server.URL, nil)
			if err != nil {
				t.Fatal(err)
			}

			response, err := client.Do(request)
			if err != nil {
				t.Fatal(err)
			}
			response.Body.Close()

			if response.StatusCode != tc.want || calls.Load() != tc.calls {
				t.Fatalf("esperado %d em %d chamadas, recebido %d em %d", tc.want, tc.calls, response.StatusCode, calls.Load())
			}
		})
	}
}

func TestAskingAgainNaoRepeteDepoisDoPrazo(t *testing.T) {
	calls := &atomic.Int32{}
	server := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		calls.Add(1)
		<-r.Context().Done()
	}))
	t.Cleanup(server.Close)
	client := askingAgain("access", &http.Client{Timeout: 50 * time.Millisecond})
	request, err := http.NewRequestWithContext(t.Context(), http.MethodGet, server.URL, nil)
	if err != nil {
		t.Fatal(err)
	}

	response, err := client.Do(request)
	if err == nil {
		response.Body.Close()
		t.Fatal("a chamada deveria estourar o prazo")
	}
	if calls.Load() != 1 {
		t.Fatalf("esperada 1 chamada, recebidas %d", calls.Load())
	}
}

func TestAskingAgainRegistraARepeticao(t *testing.T) {
	logs := captureLogs(t, "info")
	server, _ := serverReplying(t, 502, 200)
	client := askingAgain("access", &http.Client{Timeout: 5 * time.Second})
	request, err := http.NewRequestWithContext(withRequestID(t.Context(), "req-9"), http.MethodGet, server.URL, nil)
	if err != nil {
		t.Fatal(err)
	}

	response, err := client.Do(request)
	if err != nil {
		t.Fatal(err)
	}
	response.Body.Close()

	line := logs.String()
	for _, want := range []string{"read_query_asked_again", "status_502", "req-9"} {
		if !strings.Contains(line, want) {
			t.Fatalf("a linha do log deveria ter %q: %s", want, line)
		}
	}
}
