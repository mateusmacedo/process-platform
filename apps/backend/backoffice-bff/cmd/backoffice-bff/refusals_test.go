package main

import (
	"bytes"
	"context"
	"errors"
	"maps"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"slices"
	"strconv"
	"testing"

	"apps/backend/backoffice-bff/internal/relay"
)

const runOfWs1 = "/panel-api/v1/workspaces/ws-1/runs/run-1"

func TestMeasureRefusalsLevaOMesmoCodigoALinhaDoPedidoEAMedida(t *testing.T) {
	cases := []struct {
		label    string
		reply    relay.Reply
		failWith error
		request  *http.Request
		want     refusal
	}{
		{
			label:   "recusa do serviço",
			reply:   relay.Reply{Status: http.StatusConflict, Body: []byte(`{"error":{"code":"run_closed","message":"A execução terminou","requestId":"r"}}`)},
			request: signedIn(httptest.NewRequest(http.MethodGet, runOfWs1, nil)),
			want:    refusal{code: "run_closed", status: http.StatusConflict, route: "GET /panel-api/v1/workspaces/{workspaceId}/runs/{runId}"},
		},
		{
			label:    "serviço fora do ar",
			failWith: errors.New("conexão recusada"),
			request:  signedIn(httptest.NewRequest(http.MethodGet, runOfWs1, nil)),
			want:     refusal{code: "run_unavailable", status: http.StatusBadGateway, route: "GET /panel-api/v1/workspaces/{workspaceId}/runs/{runId}"},
		},
		{
			label:   "sem sessão",
			request: httptest.NewRequest(http.MethodGet, runOfWs1, nil),
			want:    refusal{code: "unauthenticated", status: http.StatusUnauthorized, route: "GET /panel-api/v1/workspaces/{workspaceId}/runs/{runId}"},
		},
		{
			label:   "rota fora da lista",
			request: signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/nao-existe", nil)),
			want:    refusal{code: "not_found", status: http.StatusNotFound, route: "/panel-api/"},
		},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			output := captureLogs(t, "info")
			var metrics bytes.Buffer
			services := newExecutionServices()
			services.run.reply = test.reply
			services.run.failWith = map[string]error{"token-da-ana": test.failWith}

			serveRequest(measureRefusals(services.router(), newMetricsWriter(&metrics, metricsService)), test.request)

			summary := requestSummary(t, output)
			if summary["code"] != test.want.code || summary["status"] != float64(test.want.status) || summary["route"] != test.want.route {
				t.Errorf("a linha do pedido deveria levar %+v: %v", test.want, summary)
			}
			assertRefusalLine(t, &metrics, test.want)
		})
	}
}

func assertRefusalLine(t *testing.T, metrics *bytes.Buffer, want refusal) {
	t.Helper()
	lines := emfLines(t, metrics)
	if len(lines) != 1 || !slices.Equal(lines[0].metricNames(), []string{"RequestRefusals"}) {
		t.Fatalf("esperava uma linha da medida por pedido recusado: %q", metrics.String())
	}
	root := maps.Clone(lines[0].root)
	delete(root, "_aws")
	expected := map[string]any{
		"RequestRefusals": float64(1),
		"Service":         "backoffice-bff",
		"Application":     "backoffice-bff",
		"code":            want.code,
		"status":          strconv.Itoa(want.status),
		"route":           want.route,
	}
	if !maps.Equal(root, expected) {
		t.Errorf("linha da medida %v, esperava %v", root, expected)
	}
}

func TestMeasureRefusalsNaoContaORestoDosPedidos(t *testing.T) {
	cases := map[string]relay.Reply{
		"sucesso":                  {Status: http.StatusOK, Body: []byte(`{"error":{"code":"run_closed"}}`)},
		"erro sem código":          {Status: http.StatusBadGateway, Body: []byte(`<html>`)},
		"texto no lugar do código": {Status: http.StatusConflict, Body: []byte(`{"error":{"code":"cliente 123"}}`)},
	}
	for label, reply := range cases {
		t.Run(label, func(t *testing.T) {
			output := captureLogs(t, "info")
			var metrics bytes.Buffer
			services := newExecutionServices()
			services.run.reply = reply

			serveRequest(measureRefusals(services.router(), newMetricsWriter(&metrics, metricsService)),
				signedIn(httptest.NewRequest(http.MethodGet, runOfWs1, nil)))

			summary := requestSummary(t, output)
			if _, present := summary["code"]; present || summary["status"] != float64(reply.Status) {
				t.Errorf("a linha não deveria levar código: %v", summary)
			}
			if metrics.Len() != 0 {
				t.Errorf("nada deveria ser contado: %q", metrics.String())
			}
		})
	}
}

func TestBuildRouterContaNoStdoutOPedidoRecusado(t *testing.T) {
	captureLogs(t, "error")
	stdout := replaceStdout(t)
	router, _, err := buildRouter(context.Background(), environment(localEnvironment()), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}

	serveRequest(router, httptest.NewRequest(http.MethodGet, "/auth/session", nil))

	written, err := os.ReadFile(stdout)
	if err != nil {
		t.Fatalf("ler o stdout: %v", err)
	}
	assertRefusalLine(t, bytes.NewBuffer(written), refusal{code: "unauthenticated", status: http.StatusUnauthorized, route: "GET /auth/session"})
}

func replaceStdout(t *testing.T) string {
	t.Helper()
	path := filepath.Join(t.TempDir(), "stdout")
	file, err := os.Create(path)
	if err != nil {
		t.Fatalf("criar o stdout de teste: %v", err)
	}
	previous := os.Stdout
	os.Stdout = file
	t.Cleanup(func() {
		os.Stdout = previous
		_ = file.Close()
	})
	return path
}
