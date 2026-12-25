package main

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"slices"
	"strings"
	"testing"
	"testing/synctest"
	"time"

	"apps/backend/activity-worker/internal/core"
)

// emfLine é uma linha EMF lida de volta, com o bloco _aws já decodificado.
type emfLine struct {
	root     map[string]any
	metadata emfMetadata
}

func emfLines(t *testing.T, output *bytes.Buffer) []emfLine {
	t.Helper()
	var lines []emfLine
	for _, raw := range strings.Split(strings.TrimSpace(output.String()), "\n") {
		var parsed struct {
			AWS emfMetadata `json:"_aws"`
		}
		var root map[string]any
		if err := json.Unmarshal([]byte(raw), &root); err != nil {
			t.Fatalf("linha EMF não é JSON: %q", raw)
		}
		if err := json.Unmarshal([]byte(raw), &parsed); err != nil {
			t.Fatalf("bloco _aws ilegível: %q", raw)
		}
		lines = append(lines, emfLine{root: root, metadata: parsed.AWS})
	}
	return lines
}

// slowConnector responde depois de um tempo fixo, com o resultado e o erro
// recebidos.
type slowConnector struct {
	delay  time.Duration
	result core.Result
	err    error
}

func (s slowConnector) Execute(context.Context, core.Request) (core.Result, error) {
	time.Sleep(s.delay)
	return s.result, s.err
}

func TestMetricsWriterEscreveUmaLinhaEMFComOServicoEAsDimensoes(t *testing.T) {
	var output bytes.Buffer
	writer := newMetricsWriter(&output, metricsService)
	writer.now = func() time.Time { return time.UnixMilli(1_765_800_000_456) }

	writer.emit([]dimension{{name: "Connector", value: "email"}},
		[]metric{{name: "ConnectorCallDuration", unit: unitMilliseconds, value: 40}},
		map[string]string{"Service": "outro", "runId": "run-1"})

	if strings.Count(output.String(), "\n") != 1 {
		t.Fatalf("esperava uma linha só: %q", output.String())
	}
	line := emfLines(t, &output)[0]
	want := emfMetadata{Timestamp: 1_765_800_000_456, CloudWatchMetrics: []emfDirective{{
		Namespace:  "ProcessPlatform",
		Dimensions: [][]string{{"Service", "Connector"}, {"Service", "Application", "Connector"}},
		Metrics:    []emfMetric{{Name: "ConnectorCallDuration", Unit: "Milliseconds"}},
	}}}
	got := line.metadata
	if got.Timestamp != want.Timestamp || len(got.CloudWatchMetrics) != 1 ||
		got.CloudWatchMetrics[0].Namespace != "ProcessPlatform" ||
		!slices.EqualFunc(got.CloudWatchMetrics[0].Dimensions, want.CloudWatchMetrics[0].Dimensions, slices.Equal[[]string]) ||
		!slices.Equal(got.CloudWatchMetrics[0].Metrics, want.CloudWatchMetrics[0].Metrics) {
		t.Fatalf("bloco _aws %+v, esperava %+v", got, want)
	}
	if line.root["Service"] != "activity-worker" || line.root["Application"] != "activity-worker" || line.root["Connector"] != "email" ||
		line.root["ConnectorCallDuration"] != float64(40) || line.root["runId"] != "run-1" {
		t.Fatalf("valores da raiz inesperados: %v", line.root)
	}
	for _, logKey := range []string{"message", "level", "time"} {
		if _, ok := line.root[logKey]; ok {
			t.Fatalf("a linha EMF não passa pelo slog e não leva %q: %v", logKey, line.root)
		}
	}
}

func TestMeasuredConnectorMedeACadaChamadaADuracaoEAFalha(t *testing.T) {
	refused := &core.CallError{Outcome: core.CallRefused, Code: "http_client_error", Message: "O destino recusou a chamada com HTTP 404."}
	cases := []struct {
		name         string
		err          error
		wantFailures float64
		wantOutcome  string
	}{
		{name: "sucesso conta zero falhas e não tem desfecho", wantFailures: 0},
		{name: "recusa do destino", err: refused, wantFailures: 1, wantOutcome: "refused"},
		{name: "chamada que não saiu", err: &core.CallError{Outcome: core.CallNotSent}, wantFailures: 1, wantOutcome: "not_sent"},
		{name: "erro sem desfecho vale como sem resposta", err: errors.New("conexão caiu"), wantFailures: 1, wantOutcome: "unanswered"},
		{name: "desfecho desconhecido vale como sem resposta", err: &core.CallError{}, wantFailures: 1, wantOutcome: "unanswered"},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			synctest.Test(t, func(t *testing.T) {
				var output bytes.Buffer
				want := core.Result{Effect: core.EffectSummary{Summary: "HTTP 201"}}
				connector := measured(core.ConnectionHTTP, slowConnector{delay: 250 * time.Millisecond, result: want, err: tc.err}, newMetricsWriter(&output, metricsService))

				result, err := connector.Execute(context.Background(), activityRequest(httpRequestV1))

				if !errors.Is(err, tc.err) || result.Effect != want.Effect {
					t.Fatalf("o conector medido devolve o que o conector devolveu: %+v, %v", result, err)
				}
				lines := emfLines(t, &output)
				if len(lines) != 1 {
					t.Fatalf("esperava uma linha por chamada: %d", len(lines))
				}
				assertConnectorLine(t, lines[0].root, tc.wantFailures, tc.wantOutcome)
			})
		})
	}
}

func assertConnectorLine(t *testing.T, root map[string]any, wantFailures float64, wantOutcome string) {
	t.Helper()
	expected := map[string]any{
		"ConnectorCallDuration": float64(250),
		"ConnectorFailures":     wantFailures,
		"Service":               "activity-worker",
		"Application":           "activity-worker",
		"Connector":             "http",
		"activity":              "http.request.v1",
		"workspaceId":           "ws",
		"runId":                 "run",
		"activationId":          "act",
	}
	for key, value := range expected {
		if root[key] != value {
			t.Errorf("%s = %v, esperava %v", key, root[key], value)
		}
	}
	outcome, hasOutcome := root["outcome"]
	if hasOutcome != (wantOutcome != "") || (hasOutcome && outcome != wantOutcome) {
		t.Errorf("desfecho %v, esperava %q", outcome, wantOutcome)
	}
}

func TestConnectorsMedemCadaConectorComOTipoDaConexao(t *testing.T) {
	handlers := connectors(config{secretPrefix: "prefixo/"}, awsClients{}, newMetricsWriter(&bytes.Buffer{}, metricsService))

	wantTypes := map[core.ActivityRef]core.ConnectionType{httpRequestV1: core.ConnectionHTTP, emailSendV1: core.ConnectionEmail}
	for ref, wantType := range wantTypes {
		handler, ok := handlers[ref].(measuredConnector)
		if !ok || handler.connector != wantType {
			t.Errorf("%s deveria ser medido como %s: %#v", ref.TaskName(), wantType, handlers[ref])
		}
	}
}
