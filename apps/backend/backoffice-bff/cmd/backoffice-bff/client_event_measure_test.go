package main

import (
	"bytes"
	"io"
	"net/http"
	"slices"
	"testing"
	"testing/synctest"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

const (
	webVitalSample        = `{"kind":"web_vital","route":"/processos","name":"LCP","value":1234.5}`
	screenReadySample     = `{"kind":"screen_ready","route":"/processos","durationMs":850}`
	actionAbandonedSample = `{"kind":"action_abandoned","route":"/processos","action":"create_process","reason":"closed","durationMs":4000}`
)

const measureCeiling = 120

func linesWithMetric(t *testing.T, output *bytes.Buffer, name string) []emfLine {
	t.Helper()
	return slices.DeleteFunc(emfLines(t, output), func(line emfLine) bool {
		return !slices.Contains(line.metricNames(), name)
	})
}

// NOTE: a métrica do EMF aceita um número ou uma lista de números na mesma linha;
// a contagem vale para as duas formas.
func observations(t *testing.T, output *bytes.Buffer, name string) int {
	t.Helper()
	total := 0
	for _, line := range linesWithMetric(t, output, name) {
		if values, ok := line.value(name).([]any); ok {
			total += len(values)
			continue
		}
		total++
	}
	return total
}

func requireDimensions(t *testing.T, line emfLine, extra ...string) {
	t.Helper()
	want := [][]string{append([]string{"Service"}, extra...), append([]string{"Service", "Application"}, extra...)}
	var got [][]string
	for _, directive := range line.metadata.CloudWatchMetrics {
		got = append(got, directive.Dimensions...)
	}
	for _, expected := range want {
		if !slices.ContainsFunc(got, func(set []string) bool { return sameElements(set, expected) }) {
			t.Errorf("falta o conjunto de dimensões %v em %v", expected, got)
		}
	}
	for _, set := range got {
		if !slices.ContainsFunc(want, func(expected []string) bool { return sameElements(set, expected) }) {
			t.Errorf("conjunto de dimensões a mais: %v", set)
		}
	}
}

func sameElements(left, right []string) bool {
	return slices.Equal(slices.Sorted(slices.Values(left)), slices.Sorted(slices.Values(right)))
}

func TestClientEventsMedeOsAvisosDeTelaSemLinhaDeLog(t *testing.T) {
	cases := map[string]struct {
		event      string
		metric     string
		dimensions []string
		values     map[string]any
	}{
		"web vital": {
			event: webVitalSample, metric: "ClientWebVital", dimensions: []string{"Route", "Name"},
			values: map[string]any{"ClientWebVital": 1234.5, "Route": "/processos", "Name": "LCP"},
		},
		"web vital fracionário": {
			event: `{"kind":"web_vital","route":"/quadro","name":"CLS","value":0.12}`, metric: "ClientWebVital",
			dimensions: []string{"Route", "Name"},
			values:     map[string]any{"ClientWebVital": 0.12, "Route": "/quadro", "Name": "CLS"},
		},
		"tela pronta": {
			event: screenReadySample, metric: "ClientScreenReady", dimensions: []string{"Route"},
			values: map[string]any{"ClientScreenReady": float64(850), "Route": "/processos"},
		},
		"ação abandonada": {
			event: actionAbandonedSample, metric: "ClientActionAbandoned", dimensions: []string{"Action", "Reason"},
			values: map[string]any{"Action": "create_process", "Reason": "closed"},
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			logs := captureLogs(t, "info")
			var metrics bytes.Buffer

			response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, &metrics), reportRequest(reportOf(test.event)))

			if response.StatusCode != http.StatusNoContent {
				t.Fatalf("esperava o aviso aceito, veio %d", response.StatusCode)
			}
			if written := len(clientEventLines(t, logs)); written != 0 {
				t.Errorf("a medida não escreve linha de log: %d", written)
			}
			lines := linesWithMetric(t, &metrics, test.metric)
			if len(lines) != 1 {
				t.Fatalf("esperava uma linha da medida %s: %s", test.metric, metrics.String())
			}
			requireDimensions(t, lines[0], test.dimensions...)
			requireFields(t, lines[0].root, test.values)
			if bytes.Contains(metrics.Bytes(), []byte(ana.Subject)) {
				t.Errorf("o id da pessoa não entra na medida: %s", metrics.String())
			}
		})
	}
}

func TestClientEventsRecusaOAvisoForaDaListaOuDosLimites(t *testing.T) {
	captureLogs(t, "info")
	cases := map[string]struct{ accepted, refused string }{
		"rota fora da lista": {
			screenReadySample, `{"kind":"screen_ready","route":"/rota-inventada","durationMs":850}`},
		"rota fora da lista no web vital": {
			webVitalSample, `{"kind":"web_vital","route":"/rota-inventada","name":"LCP","value":1}`},
		"rota fora da lista no abandono": {
			actionAbandonedSample, `{"kind":"action_abandoned","route":"/rota-inventada","action":"create_process","reason":"closed","durationMs":1}`},
		"medida desconhecida": {
			webVitalSample, `{"kind":"web_vital","route":"/processos","name":"TTFB","value":1}`},
		"web vital sem valor": {
			webVitalSample, `{"kind":"web_vital","route":"/processos","name":"LCP"}`},
		"web vital negativo": {
			webVitalSample, `{"kind":"web_vital","route":"/processos","name":"LCP","value":-1}`},
		"web vital acima do teto": {
			webVitalSample, `{"kind":"web_vital","route":"/processos","name":"LCP","value":600001}`},
		"CLS acima do teto próprio": {
			webVitalSample, `{"kind":"web_vital","route":"/processos","name":"CLS","value":10.01}`},
		"tela pronta sem duração": {
			screenReadySample, `{"kind":"screen_ready","route":"/processos"}`},
		"tela pronta acima do teto": {
			screenReadySample, `{"kind":"screen_ready","route":"/processos","durationMs":600001}`},
		"tela pronta com campo de outro tipo": {
			screenReadySample, `{"kind":"screen_ready","route":"/processos","durationMs":1,"errorName":"TypeError"}`},
		"ação fora da lista": {
			actionAbandonedSample, `{"kind":"action_abandoned","route":"/processos","action":"delete_all","reason":"closed","durationMs":1}`},
		"motivo fora da lista": {
			actionAbandonedSample, `{"kind":"action_abandoned","route":"/processos","action":"create_process","reason":"bored","durationMs":1}`},
		"abandono sem duração": {
			actionAbandonedSample, `{"kind":"action_abandoned","route":"/processos","action":"create_process","reason":"closed"}`},
		"erro de script com ação": {
			scriptErrorSample, `{"kind":"script_error","route":"/quadro","errorName":"RangeError","action":"create_process"}`},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			var metrics bytes.Buffer
			router := clientEventsRouter(&stubProvider{profile: ana}, &metrics)
			if response := answerOf(router, reportRequest(reportOf(test.accepted))); response.StatusCode != http.StatusNoContent {
				t.Fatalf("o aviso de base precisa ser aceito, veio %d", response.StatusCode)
			}
			metrics.Reset()

			response := answerOf(router, reportRequest(reportOf(test.refused)))

			if response.StatusCode != http.StatusBadRequest || errorCode(t, response) != "invalid_input" {
				t.Fatalf("esperava a recusa, veio %d", response.StatusCode)
			}
			if metrics.Len() != 0 {
				t.Errorf("o aviso recusado não é medido: %s", metrics.String())
			}
		})
	}
}

func TestClientEventsAceitaTodasAsAcoesEMotivosDaLista(t *testing.T) {
	captureLogs(t, "info")
	actions := []string{
		"create_process", "publish_version", "create_connection", "create_partner", "start_run", "decide_task",
		"resolve_incident", "invite_person", "create_workspace", "create_role", "create_card",
	}
	reasons := []string{"closed", "navigated", "unloaded", "failed"}
	router := clientEventsRouter(&stubProvider{profile: ana}, io.Discard)

	for index, action := range actions {
		reason := reasons[index%len(reasons)]
		event := `{"kind":"action_abandoned","route":"/processos","action":"` + action + `","reason":"` + reason + `","durationMs":1}`

		response := answerOf(router, reportRequest(reportOf(event)))

		if response.StatusCode != http.StatusNoContent {
			t.Errorf("ação %q com motivo %q recusada: %d", action, reason, response.StatusCode)
		}
	}
}

func TestClientEventsDaUmaCotaPropriaAsMedidas(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		logs := captureLogs(t, "info")
		var metrics bytes.Buffer
		provider := &stubProvider{profile: ana}
		router := clientEventsRouter(provider, &metrics)
		ten := reportOf(slices.Repeat([]string{screenReadySample}, maxClientEventsPerReport)...)

		for range measureCeiling/maxClientEventsPerReport + 1 {
			if response := answerOf(router, reportRequest(ten)); response.StatusCode != http.StatusNoContent {
				t.Fatalf("o que passa da cota não vira erro do painel: %d", response.StatusCode)
			}
		}
		if measured := observations(t, &metrics, "ClientScreenReady"); measured != measureCeiling {
			t.Fatalf("esperava %d medidas até a cota, vieram %d", measureCeiling, measured)
		}

		errorsReport := reportOf(slices.Repeat([]string{scriptErrorSample}, maxClientEventsPerReport)...)
		for range 4 {
			answerOf(router, reportRequest(errorsReport))
		}
		if written := len(clientEventLines(t, logs)); written != clientEventLinesPerWindow {
			t.Fatalf("as medidas não gastam a cota dos erros: %d linhas", written)
		}

		metrics.Reset()
		provider.profile = core.Profile{Subject: "sub-2"}
		answerOf(router, reportRequest(reportOf(screenReadySample)))
		if measured := observations(t, &metrics, "ClientScreenReady"); measured != 1 {
			t.Fatalf("a cota é de cada pessoa: %d", measured)
		}

		metrics.Reset()
		provider.profile = ana
		time.Sleep(clientEventWindow)
		answerOf(router, reportRequest(reportOf(screenReadySample)))
		if measured := observations(t, &metrics, "ClientScreenReady"); measured != 1 {
			t.Fatalf("a janela seguinte recomeça a cota: %d", measured)
		}
	})
}

func TestClientEventsNaoMedeOQueOsErrosGastaram(t *testing.T) {
	captureLogs(t, "info")
	var metrics bytes.Buffer
	router := clientEventsRouter(&stubProvider{profile: ana}, &metrics)
	errorsReport := reportOf(slices.Repeat([]string{scriptErrorSample}, maxClientEventsPerReport)...)
	for range 5 {
		answerOf(router, reportRequest(errorsReport))
	}
	metrics.Reset()

	answerOf(router, reportRequest(reportOf(screenReadySample)))

	if measured := observations(t, &metrics, "ClientScreenReady"); measured != 1 {
		t.Fatalf("os erros não gastam a cota das medidas: %d", measured)
	}
}
