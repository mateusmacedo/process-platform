package main

import (
	"bytes"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"slices"
	"strings"
	"testing"
	"testing/synctest"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

const (
	screenErrorSample   = `{"kind":"screen_error","route":"/processos/execucao","errorName":"TypeError","digest":"1234@E394"}`
	scriptErrorSample   = `{"kind":"script_error","route":"/quadro","errorName":"RangeError"}`
	requestFailedSample = `{"kind":"request_failed","route":"/quadro","method":"GET","apiRoute":"/v1/workspaces/{id}/boards","reason":"timeout","durationMs":10000}`
)

func reportOf(events ...string) string {
	return `{"appVersion":"1.4.0","workspaceId":"ws-1","events":[` + strings.Join(events, ",") + `]}`
}

func clientEventsRouter(provider sessionStub, metricsOut io.Writer) http.Handler {
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		panic(err)
	}
	sessions := core.NewSessions(provider, provider, &stubAuthorizations{})
	return newRouter(authHandlers{sessions: sessions}, protection,
		clientEventReports(sessions, cookies{}, newMetricsWriter(metricsOut, metricsService)))
}

func reportRequest(body string) *http.Request {
	request := httptest.NewRequest(http.MethodPost, clientEventsPath, strings.NewReader(body))
	return withCookie(writingFromPanel(request), idCookie, "id-da-ana")
}

func answerOf(router http.Handler, request *http.Request) *http.Response {
	recorder := httptest.NewRecorder()
	router.ServeHTTP(recorder, request)
	return recorder.Result()
}

func clientEventLines(t *testing.T, logs *bytes.Buffer) []map[string]any {
	t.Helper()
	return slices.DeleteFunc(logLines(t, logs), func(line map[string]any) bool {
		return line["message"] != "client_event"
	})
}

func requireFields(t *testing.T, line, want map[string]any) {
	t.Helper()
	for field, value := range want {
		if line[field] != value {
			t.Errorf("campo %q: esperava %v, veio %v", field, value, line[field])
		}
	}
}

func requireNoFields(t *testing.T, line map[string]any, absent []string) {
	t.Helper()
	for _, field := range absent {
		if _, present := line[field]; present {
			t.Errorf("o campo %q não é deste tipo de erro: %v", field, line)
		}
	}
}

func TestClientEventsEscreveUmaLinhaPorErroDoNavegador(t *testing.T) {
	tests := map[string]struct {
		event  string
		want   map[string]any
		absent []string
	}{
		"erro de tela": {
			event:  screenErrorSample,
			want:   map[string]any{"kind": "screen_error", "route": "/processos/execucao", "errorName": "TypeError", "digest": "1234@E394"},
			absent: []string{"method", "apiRoute", "reason", "durationMs"},
		},
		"erro de script, sem o resumo do Next": {
			event:  scriptErrorSample,
			want:   map[string]any{"kind": "script_error", "route": "/quadro", "errorName": "RangeError"},
			absent: []string{"digest", "method", "apiRoute", "reason", "durationMs"},
		},
		"pedido que não chegou ao BFF": {
			event: requestFailedSample,
			want: map[string]any{
				"kind": "request_failed", "route": "/quadro", "method": "GET",
				"apiRoute": "/v1/workspaces/{id}/boards", "reason": "timeout", "durationMs": float64(10000),
			},
			absent: []string{"errorName", "digest"},
		},
	}
	for name, test := range tests {
		t.Run(name, func(t *testing.T) {
			logs := captureLogs(t, "info")
			request := reportRequest(reportOf(test.event))
			request.Header.Set("X-Request-Id", "req-7")

			response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, io.Discard), request)

			if response.StatusCode != http.StatusNoContent || response.Header.Get("cache-control") != "no-store" {
				t.Fatalf("resposta inesperada: %d %v", response.StatusCode, response.Header)
			}
			lines := clientEventLines(t, logs)
			if len(lines) != 1 {
				t.Fatalf("esperava uma linha do relato: %v", lines)
			}
			test.want["level"] = "warn"
			test.want["requestId"] = "req-7"
			test.want["workspaceId"] = "ws-1"
			test.want["appVersion"] = "1.4.0"
			requireFields(t, lines[0], test.want)
			requireNoFields(t, lines[0], test.absent)
		})
	}
}

func TestClientEventsSemWorkspaceEscreveALinhaSemEle(t *testing.T) {
	logs := captureLogs(t, "info")

	response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, io.Discard),
		reportRequest(`{"appVersion":"local","events":[`+scriptErrorSample+`]}`))

	lines := clientEventLines(t, logs)
	if response.StatusCode != http.StatusNoContent || len(lines) != 1 {
		t.Fatalf("resposta %d com %d linhas", response.StatusCode, len(lines))
	}
	if _, present := lines[0]["workspaceId"]; present {
		t.Fatalf("a linha não deveria levar o workspace: %v", lines[0])
	}
}

func TestClientEventsRecusaOQueFogeDoEsquemaFechado(t *testing.T) {
	elevenEvents := strings.TrimSuffix(strings.Repeat(scriptErrorSample+",", 11), ",")
	tests := map[string]string{
		"corpo que não é JSON":                    `{`,
		"conteúdo depois do relato":               reportOf(scriptErrorSample) + `{}`,
		"mensagem do erro":                        reportOf(`{"kind":"script_error","route":"/quadro","errorName":"TypeError","message":"x is undefined"}`),
		"pilha do erro":                           reportOf(`{"kind":"script_error","route":"/quadro","errorName":"TypeError","stack":"at f"}`),
		"rota com id":                             reportOf(`{"kind":"script_error","route":"/quadro/b-19","errorName":"TypeError"}`),
		"rota com consulta":                       reportOf(`{"kind":"script_error","route":"/quadro?cartao=c","errorName":"TypeError"}`),
		"rota ausente":                            reportOf(`{"kind":"script_error","errorName":"TypeError"}`),
		"rota longa demais":                       reportOf(`{"kind":"script_error","route":"/` + strings.Repeat("a", maxClientEventRouteLength) + `","errorName":"TypeError"}`),
		"nome de erro com texto":                  reportOf(`{"kind":"script_error","route":"/quadro","errorName":"não achei a Ana"}`),
		"erro sem nome":                           reportOf(`{"kind":"screen_error","route":"/quadro"}`),
		"resumo fora do formato":                  reportOf(`{"kind":"screen_error","route":"/quadro","errorName":"Error","digest":"a b"}`),
		"tipo desconhecido":                       reportOf(`{"kind":"web_vital","route":"/quadro","errorName":"Error"}`),
		"erro de tela com campo de pedido":        reportOf(`{"kind":"screen_error","route":"/quadro","errorName":"Error","method":"GET"}`),
		"pedido com nome de erro":                 reportOf(strings.Replace(requestFailedSample, `"method"`, `"errorName":"TypeError","method"`, 1)),
		"pedido com id na rota da API":            reportOf(strings.Replace(requestFailedSample, "{id}", "WS-19", 1)),
		"pedido com método desconhecido":          reportOf(strings.Replace(requestFailedSample, "GET", "TRACE", 1)),
		"pedido com motivo desconhecido":          reportOf(strings.Replace(requestFailedSample, "timeout", "dns", 1)),
		"pedido sem a duração":                    reportOf(strings.Replace(requestFailedSample, `,"durationMs":10000`, "", 1)),
		"pedido com duração negativa":             reportOf(strings.Replace(requestFailedSample, "10000", "-1", 1)),
		"pedido com duração acima do limite":      reportOf(strings.Replace(requestFailedSample, "10000", "600001", 1)),
		"workspace fora do formato":               strings.Replace(reportOf(scriptErrorSample), "ws-1", "ws/1", 1),
		"versão ausente":                          `{"events":[` + scriptErrorSample + `]}`,
		"nenhum evento":                           reportOf(),
		"mais eventos do que cabem num só relato": reportOf(elevenEvents),
	}
	for name, body := range tests {
		t.Run(name, func(t *testing.T) {
			logs := captureLogs(t, "info")
			var metrics bytes.Buffer

			response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, &metrics), reportRequest(body))

			if response.StatusCode != http.StatusBadRequest || errorCode(t, response) != "invalid_input" {
				t.Fatalf("esperava a recusa do relato: %d", response.StatusCode)
			}
			if lines := clientEventLines(t, logs); len(lines) != 0 || metrics.Len() != 0 {
				t.Fatalf("o relato recusado não é escrito nem medido: %v %s", lines, metrics.String())
			}
		})
	}
}

func TestClientEventsRecusaOCorpoAcimaDoLimite(t *testing.T) {
	captureLogs(t, "info")
	tests := map[string]string{
		"no meio do relato": reportOf(scriptErrorSample + strings.Repeat(" ", maxClientEventsBytes)),
		"depois do relato":  reportOf(scriptErrorSample) + strings.Repeat(" ", maxClientEventsBytes),
	}
	for name, body := range tests {
		t.Run(name, func(t *testing.T) {
			response := answerOf(clientEventsRouter(&stubProvider{profile: ana}, io.Discard), reportRequest(body))

			if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
				t.Fatalf("esperava a recusa pelo tamanho: %d", response.StatusCode)
			}
		})
	}
}

func TestClientEventsExigeSessaoEOrigemDoPainel(t *testing.T) {
	captureLogs(t, "info")
	fromAnotherSite := reportRequest(reportOf(scriptErrorSample))
	fromAnotherSite.Header.Set("Origin", "https://outro.example")
	fromAnotherSite.Header.Set("Sec-Fetch-Site", "cross-site")
	tests := map[string]struct {
		provider *stubProvider
		request  *http.Request
		status   int
	}{
		"sem sessão": {
			provider: &stubProvider{},
			request:  httptest.NewRequest(http.MethodPost, clientEventsPath, strings.NewReader(reportOf(scriptErrorSample))),
			status:   http.StatusUnauthorized,
		},
		"provedor de identidade fora do ar": {
			provider: &stubProvider{identifyError: errProviderDown},
			request:  reportRequest(reportOf(scriptErrorSample)),
			status:   http.StatusBadGateway,
		},
		"outro site": {
			provider: &stubProvider{profile: ana},
			request:  fromAnotherSite,
			status:   http.StatusForbidden,
		},
	}
	for name, test := range tests {
		t.Run(name, func(t *testing.T) {
			response := answerOf(clientEventsRouter(test.provider, io.Discard), test.request)

			if response.StatusCode != test.status {
				t.Fatalf("esperava %d, veio %d", test.status, response.StatusCode)
			}
		})
	}
}

func TestClientEventsRegravaOsCookiesDaSessaoRenovada(t *testing.T) {
	captureLogs(t, "info")
	provider := &stubProvider{profile: ana, refreshed: core.Tokens{IDToken: "id-novo", AccessToken: "access-novo", RefreshToken: "refresh-novo"}}
	request := writingFromPanel(httptest.NewRequest(http.MethodPost, clientEventsPath, strings.NewReader(reportOf(scriptErrorSample))))

	response := answerOf(clientEventsRouter(provider, io.Discard), request)

	renewed := cookieNamed(response, accessCookie)
	if response.StatusCode != http.StatusNoContent || renewed == nil || renewed.Value != "access-novo" {
		t.Fatalf("esperava os cookies renovados: %d %+v", response.StatusCode, renewed)
	}
}

func TestClientEventsMedePorTipo(t *testing.T) {
	captureLogs(t, "info")
	var metrics bytes.Buffer

	answerOf(clientEventsRouter(&stubProvider{profile: ana}, &metrics),
		reportRequest(reportOf(requestFailedSample, screenErrorSample, requestFailedSample)))

	lines := emfLines(t, &metrics)
	if len(lines) != 2 {
		t.Fatalf("esperava uma linha por tipo: %s", metrics.String())
	}
	wantCounts := map[string]float64{"screen_error": 1, "request_failed": 2}
	for _, line := range lines {
		kind, _ := line.value("Kind").(string)
		if line.value(metricClientEvents) != wantCounts[kind] || line.value(metricClientEventsUnwritten) != float64(0) {
			t.Errorf("contagem inesperada do tipo %q: %v", kind, line.root)
		}
	}
}

func TestClientEventsContaSemEscreverOQuePassaDoTetoDaPessoa(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		logs := captureLogs(t, "info")
		var metrics bytes.Buffer
		provider := &stubProvider{profile: ana}
		router := clientEventsRouter(provider, &metrics)
		full := reportOf(slices.Repeat([]string{scriptErrorSample}, 9)...)

		for range 5 {
			answerOf(router, reportRequest(full))
		}
		if written := len(clientEventLines(t, logs)); written != clientEventLinesPerWindow {
			t.Fatalf("esperava %d linhas até o teto, vieram %d", clientEventLinesPerWindow, written)
		}
		last := emfLines(t, &metrics)[4]
		if last.value(metricClientEvents) != float64(9) || last.value(metricClientEventsUnwritten) != float64(5) {
			t.Fatalf("o que passa do teto é contado à parte: %v", last.root)
		}

		provider.profile = core.Profile{Subject: "sub-2"}
		answerOf(router, reportRequest(reportOf(scriptErrorSample)))
		if written := len(clientEventLines(t, logs)); written != clientEventLinesPerWindow+1 {
			t.Fatalf("o teto é de cada pessoa: %d linhas", written)
		}

		provider.profile = ana
		time.Sleep(clientEventWindow)
		answerOf(router, reportRequest(reportOf(scriptErrorSample)))
		if written := len(clientEventLines(t, logs)); written != clientEventLinesPerWindow+2 {
			t.Fatalf("a janela seguinte recomeça a contagem: %d linhas", written)
		}
	})
}

func TestClientEventsNaoLevaAAutorizacaoDaPessoa(t *testing.T) {
	captureLogs(t, "info")
	authorizations := &stubAuthorizations{}
	sessions := core.NewSessions(&stubProvider{profile: ana}, &stubProvider{profile: ana}, authorizations)
	mux := http.NewServeMux()
	clientEventReports(sessions, cookies{}, newMetricsWriter(io.Discard, metricsService)).register(mux)

	response := answerOf(mux, reportRequest(reportOf(scriptErrorSample)))

	if response.StatusCode != http.StatusNoContent || fmt.Sprint(*authorizations) != fmt.Sprint(stubAuthorizations{}) {
		t.Fatalf("o relato não consulta a autorização: %d %+v", response.StatusCode, *authorizations)
	}
}
