package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"net/http"
	"testing"
)

const (
	verificationSample = `{"kind":"simulation_verified","route":"/processos","durationMs":42000,"boundary":"diverged","origin":"assisted"}`
	verifyRuleSample   = `{"kind":"action_abandoned","route":"/processos","action":"verify_rule","reason":"closed","durationMs":4000}`
)

func logLineWithBoundary(t *testing.T, logs *bytes.Buffer) map[string]any {
	t.Helper()
	scanner := bufio.NewScanner(bytes.NewReader(logs.Bytes()))
	for scanner.Scan() {
		var line map[string]any
		if err := json.Unmarshal(scanner.Bytes(), &line); err != nil {
			t.Fatalf("linha de log fora do JSON: %v", err)
		}
		if _, ok := line["boundary"]; ok {
			return line
		}
	}
	return nil
}

func TestClientEventsMedeAVerificacaoDaRegra(t *testing.T) {
	var metrics bytes.Buffer

	response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, &metrics), reportRequest(reportOf(verificationSample)))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("esperava o aviso aceito, veio %d", response.StatusCode)
	}
	lines := linesWithMetric(t, &metrics, "ClientSimulationVerified")
	if len(lines) != 1 {
		t.Fatalf("esperava uma linha da medida: %s", metrics.String())
	}
	requireDimensions(t, lines[0], "Boundary", "Origin")
	requireFields(t, lines[0].root, map[string]any{
		"ClientSimulationVerified": float64(42000), "Boundary": "diverged", "Origin": "assisted",
	})
}

func TestClientEventsEscreveAFronteiraEAOrigemLegiveisNoLog(t *testing.T) {
	logs := captureLogs(t, "info")
	var metrics bytes.Buffer

	response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, &metrics), reportRequest(reportOf(verificationSample)))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("esperava o aviso aceito, veio %d", response.StatusCode)
	}
	line := logLineWithBoundary(t, logs)
	if line == nil {
		t.Fatalf("nenhuma linha leva a fronteira: %s", logs.String())
	}
	if line["boundary"] != "diverged" || line["origin"] != "assisted" {
		t.Errorf("fronteira e origem precisam ser legíveis: %v", line)
	}
}

func TestClientEventsRecusaAVerificacaoForaDoEsquema(t *testing.T) {
	cases := map[string]string{
		"expressão no corpo":          `{"kind":"simulation_verified","route":"/processos","durationMs":1,"boundary":"matched","origin":"manual","expression":"etapas.pedido.valor > 1000"}`,
		"valor testado no corpo":      `{"kind":"simulation_verified","route":"/processos","durationMs":1,"boundary":"matched","origin":"manual","value":1000}`,
		"nome no corpo":               `{"kind":"simulation_verified","route":"/processos","durationMs":1,"boundary":"matched","origin":"manual","name":"Alçada"}`,
		"fronteira fora da lista":     `{"kind":"simulation_verified","route":"/processos","durationMs":1,"boundary":"1000.00","origin":"manual"}`,
		"origem fora da lista":        `{"kind":"simulation_verified","route":"/processos","durationMs":1,"boundary":"matched","origin":"robot"}`,
		"sem fronteira":               `{"kind":"simulation_verified","route":"/processos","durationMs":1,"origin":"manual"}`,
		"sem origem":                  `{"kind":"simulation_verified","route":"/processos","durationMs":1,"boundary":"matched"}`,
		"sem duração":                 `{"kind":"simulation_verified","route":"/processos","boundary":"matched","origin":"manual"}`,
		"duração acima do teto":       `{"kind":"simulation_verified","route":"/processos","durationMs":600001,"boundary":"matched","origin":"manual"}`,
		"fronteira em outro aviso":    `{"kind":"screen_ready","route":"/processos","durationMs":1,"boundary":"matched"}`,
		"origem em aviso de abandono": `{"kind":"action_abandoned","route":"/processos","action":"verify_rule","reason":"closed","durationMs":1,"origin":"manual"}`,
	}
	for name, refused := range cases {
		t.Run(name, func(t *testing.T) {
			var metrics bytes.Buffer
			router := clientEventsRouter(&stubProvider{profile: ana}, &metrics)
			if response := answerOf(router, reportRequest(reportOf(verificationSample))); response.StatusCode != http.StatusNoContent {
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

func TestClientEventsMedeOAbandonoDaVerificacao(t *testing.T) {
	var metrics bytes.Buffer

	response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, &metrics), reportRequest(reportOf(verifyRuleSample)))

	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("esperava o aviso aceito, veio %d", response.StatusCode)
	}
	lines := linesWithMetric(t, &metrics, "ClientActionAbandoned")
	if len(lines) != 1 {
		t.Fatalf("esperava o abandono medido: %s", metrics.String())
	}
	requireFields(t, lines[0].root, map[string]any{"Action": "verify_rule", "Reason": "closed"})
}
