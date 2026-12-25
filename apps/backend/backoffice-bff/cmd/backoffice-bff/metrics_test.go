package main

import (
	"bytes"
	"encoding/json"
	"slices"
	"strings"
	"testing"
	"time"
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
		if raw == "" {
			continue
		}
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

func (l emfLine) value(name string) any {
	return l.root[name]
}

func (l emfLine) metricNames() []string {
	var names []string
	for _, directive := range l.metadata.CloudWatchMetrics {
		for _, declared := range directive.Metrics {
			names = append(names, declared.Name)
		}
	}
	return names
}

func TestMetricsWriterEscreveUmaLinhaEMFPorMedicao(t *testing.T) {
	var output bytes.Buffer
	writer := newMetricsWriter(&output, metricsService)
	writer.now = func() time.Time { return time.UnixMilli(1_765_800_000_123) }

	writer.emit(nil, []metric{
		{name: "RealtimeOwnerQueries", unit: unitCount, value: 7},
		{name: "RealtimeConnectionDuration", unit: unitMilliseconds, value: 1500},
	}, map[string]string{"requestId": "req-1"})

	if !strings.HasSuffix(output.String(), "}\n") || strings.Count(output.String(), "\n") != 1 {
		t.Fatalf("esperava uma linha JSON terminada em quebra de linha: %q", output.String())
	}
	line := emfLines(t, &output)[0]
	if line.metadata.Timestamp != 1_765_800_000_123 || len(line.metadata.CloudWatchMetrics) != 1 {
		t.Fatalf("bloco _aws inesperado: %+v", line.metadata)
	}
	directive := line.metadata.CloudWatchMetrics[0]
	wantDimensions := [][]string{{"Service"}, {"Service", "Application"}}
	if directive.Namespace != "ProcessPlatform" || !slices.EqualFunc(directive.Dimensions, wantDimensions, slices.Equal[[]string]) {
		t.Fatalf("namespace ou dimensões inesperados: %+v", directive)
	}
	wantMetrics := []emfMetric{{Name: "RealtimeOwnerQueries", Unit: "Count"}, {Name: "RealtimeConnectionDuration", Unit: "Milliseconds"}}
	if !slices.Equal(directive.Metrics, wantMetrics) {
		t.Fatalf("métricas declaradas inesperadas: %+v", directive.Metrics)
	}
	if line.value("Service") != "backoffice-bff" || line.value("Application") != "backoffice-bff" || line.value("RealtimeOwnerQueries") != float64(7) ||
		line.value("RealtimeConnectionDuration") != float64(1500) || line.value("requestId") != "req-1" {
		t.Fatalf("valores da raiz inesperados: %v", line.root)
	}
}

func TestMetricsWriterNaoPassaPeloFormatoNemPelaRedacaoDoLog(t *testing.T) {
	var output bytes.Buffer

	newMetricsWriter(&output, metricsService).emit(nil, []metric{{name: "RealtimeEventsSent", unit: unitCount, value: 3}}, nil)

	line := emfLines(t, &output)[0]
	_, metadataIntact := line.value("_aws").(map[string]any)
	if line.value("RealtimeEventsSent") != float64(3) || !metadataIntact {
		t.Fatalf("a linha EMF não deveria ser redigida: %v", line.root)
	}
	for _, logKey := range []string{"message", "level", "time", "msg"} {
		if _, ok := line.root[logKey]; ok {
			t.Fatalf("a linha EMF não é uma linha do slog, e não leva %q: %v", logKey, line.root)
		}
	}
}

func TestMetricsWriterDeclaraAsDimensoesExtrasDepoisDoService(t *testing.T) {
	var output bytes.Buffer

	newMetricsWriter(&output, metricsService).emit(
		[]dimension{{name: "Connector", value: "http"}},
		[]metric{{name: "ConnectorFailures", unit: unitCount, value: 1}},
		map[string]string{"Service": "outro", "Application": "outra", "Connector": "outro"})

	line := emfLines(t, &output)[0]
	wantDimensions := [][]string{{"Service", "Connector"}, {"Service", "Application", "Connector"}}
	if !slices.EqualFunc(line.metadata.CloudWatchMetrics[0].Dimensions, wantDimensions, slices.Equal[[]string]) {
		t.Fatalf("dimensões inesperadas: %+v", line.metadata.CloudWatchMetrics[0].Dimensions)
	}
	if line.value("Service") != "backoffice-bff" || line.value("Application") != "backoffice-bff" || line.value("Connector") != "http" {
		t.Fatalf("a propriedade não pode encobrir uma dimensão: %v", line.root)
	}
}
