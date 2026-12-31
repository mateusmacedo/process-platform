package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"net/http"
	"testing"
)

const recheckSample = `{"kind":"recheck_blocked","route":"/processos/tarefas","stage":"complete","reason":"task_changed"}`

func recheckEvent(stage, reason string) string {
	return `{"kind":"recheck_blocked","route":"/processos/tarefas","stage":"` + stage + `","reason":"` + reason + `"}`
}

func logLineWithMessage(t *testing.T, logs *bytes.Buffer, message string) map[string]any {
	t.Helper()
	scanner := bufio.NewScanner(bytes.NewReader(logs.Bytes()))
	for scanner.Scan() {
		var line map[string]any
		if err := json.Unmarshal(scanner.Bytes(), &line); err != nil {
			t.Fatalf("linha de log fora do JSON: %v", err)
		}
		if line["message"] == message {
			return line
		}
	}
	return nil
}

func TestClientEventsMedeAReleituraBarradaPorEtapaEMotivo(t *testing.T) {
	reasons := []string{"assistance_disabled", "permission_lost", "task_changed", "session_unavailable", "read_failed"}
	for _, stage := range []string{"insert", "complete"} {
		for _, reason := range reasons {
			t.Run(stage+" "+reason, func(t *testing.T) {
				var metrics bytes.Buffer
				router := clientEventsRouter(&stubProvider{profile: ana}, &metrics)

				response := answerOf(router, reportRequest(reportOf(recheckEvent(stage, reason))))

				if response.StatusCode != http.StatusNoContent {
					t.Fatalf("esperava o aviso aceito, veio %d", response.StatusCode)
				}
				lines := linesWithMetric(t, &metrics, "ClientRecheckBlocked")
				if len(lines) != 1 {
					t.Fatalf("esperava uma linha da medida: %s", metrics.String())
				}
				requireDimensions(t, lines[0], "Stage", "Reason")
				requireFields(t, lines[0].root, map[string]any{
					"ClientRecheckBlocked": float64(1), "Stage": stage, "Reason": reason,
				})
			})
		}
	}
}

func TestClientEventsRegistraAReleituraBarradaEmInfo(t *testing.T) {
	logs := captureLogs(t, "info")
	var metrics bytes.Buffer

	response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, &metrics), reportRequest(reportOf(recheckSample)))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("esperava o aviso aceito, veio %d", response.StatusCode)
	}
	line := logLineWithMessage(t, logs, "client_recheck_blocked")
	if line == nil {
		t.Fatalf("nenhuma linha client_recheck_blocked: %s", logs.String())
	}
	requireFields(t, line, map[string]any{
		"level": "info", "stage": "complete", "reason": "task_changed", "route": "/processos/tarefas",
	})
}

func TestClientEventsRecusaAReleituraBarradaForaDoEsquema(t *testing.T) {
	const prefix = `{"kind":"recheck_blocked","route":"/processos/tarefas","stage":"insert","reason":"read_failed",`
	cases := map[string]string{
		"etapa fora da lista":   recheckEvent("send", "read_failed"),
		"motivo fora da lista":  recheckEvent("insert", "Outra pessoa assumiu a tarefa."),
		"sem etapa":             `{"kind":"recheck_blocked","route":"/processos/tarefas","reason":"read_failed"}`,
		"sem motivo":            `{"kind":"recheck_blocked","route":"/processos/tarefas","stage":"insert"}`,
		"tarefa no corpo":       prefix + `"taskId":"run-1.a-1"}`,
		"cartão no corpo":       prefix + `"cardId":"card-1"}`,
		"campo no corpo":        prefix + `"fieldId":"f-1"}`,
		"texto no corpo":        prefix + `"text":"Comprar notebook."}`,
		"duração no corpo":      prefix + `"durationMs":1}`,
		"nome no corpo":         prefix + `"name":"Motivo"}`,
		"valor no corpo":        prefix + `"value":1}`,
		"ação no corpo":         prefix + `"action":"decide_task"}`,
		"fronteira no corpo":    prefix + `"boundary":"matched"}`,
		"etapa na tela pronta":  `{"kind":"screen_ready","route":"/processos","durationMs":1,"stage":"insert"}`,
		"etapa no erro de tela": `{"kind":"screen_error","route":"/processos","errorName":"TypeError","stage":"insert"}`,
		"etapa no abandono":     `{"kind":"action_abandoned","route":"/processos","action":"decide_task","reason":"closed","durationMs":1,"stage":"insert"}`,
		"motivo na tela pronta": `{"kind":"screen_ready","route":"/processos","durationMs":1,"reason":"read_failed"}`,
		"motivo no abandono":    `{"kind":"action_abandoned","route":"/processos","action":"decide_task","reason":"task_changed","durationMs":1}`,
	}
	for name, refused := range cases {
		t.Run(name, func(t *testing.T) {
			var metrics bytes.Buffer
			router := clientEventsRouter(&stubProvider{profile: ana}, &metrics)
			if response := answerOf(router, reportRequest(reportOf(recheckSample))); response.StatusCode != http.StatusNoContent {
				t.Fatalf("o aviso de base precisa ser aceito, veio %d", response.StatusCode)
			}
			metrics.Reset()

			response := answerOf(router, reportRequest(reportOf(refused)))

			if response.StatusCode != http.StatusBadRequest || errorCode(t, response) != "invalid_input" {
				t.Fatalf("esperava a recusa, veio %d", response.StatusCode)
			}
			if metrics.Len() != 0 {
				t.Errorf("o aviso recusado não é medido: %s", metrics.String())
			}
		})
	}
}
