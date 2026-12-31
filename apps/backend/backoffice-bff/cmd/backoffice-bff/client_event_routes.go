package main

import (
	"context"
	"errors"
	"log/slog"
	"net/http"
	"strconv"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: a rota do relato de erro do navegador; o contrato dela é o OpenAPI do
// BFF (openapi/openapi.yaml).
const clientEventsPath = panelAPIPrefix + "/v1/client-events"

var clientEventRoutePatterns = []string{"POST " + clientEventsPath}

const maxClientEventsBytes = 4 << 10

// clientEventRoutes recebe do painel o que só o navegador viu. O erro (a tela que
// quebrou, o script que falhou e o pedido que não chegou ao BFF) vira uma linha de
// log e entra na medida; o tempo de tela e a ação abandonada viram só medida, e a
// simulação verificada e a releitura barrada, medida e linha de log. Nada é
// guardado nem repassado a outro serviço.
type clientEventRoutes struct {
	sessions *core.Sessions
	cookies  cookies
	metrics  *metricsWriter
	lines    *clientEventCeiling
	measures *clientEventCeiling
}

func clientEventReports(sessions *core.Sessions, sessionCookies cookies, metrics *metricsWriter) clientEventRoutes {
	return clientEventRoutes{
		sessions: sessions,
		cookies:  sessionCookies,
		metrics:  metrics,
		lines:    newClientEventCeiling(clientEventLinesPerWindow),
		measures: newClientEventCeiling(clientEventMeasuresPerWindow),
	}
}

func (h clientEventRoutes) register(mux *http.ServeMux) {
	for _, pattern := range clientEventRoutePatterns {
		mux.HandleFunc(pattern, withoutCaching(h.receive))
	}
}

func (h clientEventRoutes) pathPrefix() string { return panelAPIPrefix }

func (h clientEventRoutes) receive(w http.ResponseWriter, r *http.Request) {
	person, ok := h.person(w, r)
	if !ok {
		return
	}
	report, ok := readClientEventReport(w, r)
	if !ok {
		return
	}
	failures, observations := splitClientEvents(report.Events)
	written := h.lines.take(person, len(failures))
	for _, event := range failures[:written] {
		slog.WarnContext(r.Context(), "client_event", report.logAttributes(event)...)
	}
	h.countFailures(failures, written)
	h.observe(r.Context(), report, observations, h.measures.take(person, len(observations)))
	w.WriteHeader(http.StatusNoContent)
}

func splitClientEvents(events []clientEvent) (failures, observations []clientEvent) {
	for _, event := range events {
		if event.isMeasure() {
			observations = append(observations, event)
		} else {
			failures = append(failures, event)
		}
	}
	return failures, observations
}

// person devolve quem está logado, com os cookies regravados quando a sessão foi
// renovada.
//
// WHY: o relato só vira log e medida, e por isso basta a identidade; consultar a
// autorização custaria uma chamada ao access por erro de tela.
func (h clientEventRoutes) person(w http.ResponseWriter, r *http.Request) (string, bool) {
	session, err := h.sessions.Identified(r.Context(), h.cookies.sessionTokens(r))
	if errors.Is(err, core.ErrUnauthenticated) {
		refuseEndedSession(w, r, h.cookies, err)
		return "", false
	}
	if err != nil {
		slog.ErrorContext(r.Context(), "client_event_session_check_failed", "error", err)
		writeError(w, r, http.StatusBadGateway, "identity_unavailable", "Não foi possível verificar a sessão agora")
		return "", false
	}
	if session.Renewed != nil {
		h.cookies.setSession(w, *session.Renewed)
	}
	return session.Profile.Subject, true
}

// readClientEventReport lê o relato no esquema fechado do contrato.
//
// WHY: o campo desconhecido é recusado, e não ignorado, para a mensagem do erro,
// a pilha e o endereço com ids nunca chegarem aqui por engano do painel.
func readClientEventReport(w http.ResponseWriter, r *http.Request) (clientEventReport, bool) {
	var report clientEventReport
	err := readClosedJSON(w, r, maxClientEventsBytes, &report)
	if errors.Is(err, errBodyTooLarge) {
		writeError(w, r, http.StatusRequestEntityTooLarge, "payload_too_large", "O relato é grande demais")
		return clientEventReport{}, false
	}
	if err != nil || !report.valid() {
		writeError(w, r, http.StatusBadRequest, "invalid_input", "O relato de erro do navegador é inválido")
		return clientEventReport{}, false
	}
	return report, true
}

// Nomes das métricas do relato do navegador.
const (
	metricClientEvents             = "ClientEvents"
	metricClientEventsUnwritten    = "ClientEventsUnwritten"
	metricClientMeasuresUnrecorded = "ClientMeasuresUnrecorded"
	metricClientWebVital           = "ClientWebVital"
	metricClientScreenReady        = "ClientScreenReady"
	metricClientActionAbandoned    = "ClientActionAbandoned"
	metricClientSimulationVerified = "ClientSimulationVerified"
	metricClientRecheckBlocked     = "ClientRecheckBlocked"
	clientEventKindDimension       = "Kind"
	clientRouteDimension           = "Route"
	clientVitalDimension           = "Name"
	clientActionDimension          = "Action"
	clientReasonDimension          = "Reason"
	clientBoundaryDimension        = "Boundary"
	clientOriginDimension          = "Origin"
	clientStageDimension           = "Stage"
)

// countFailures conta os erros do envio por tipo, numa linha por tipo: todos os
// recebidos e, à parte, os que passaram do teto e ficaram sem linha de log.
func (h clientEventRoutes) countFailures(failures []clientEvent, written int) {
	received := countByKind(failures)
	unwritten := countByKind(failures[written:])
	for _, kind := range clientEventKinds {
		if received[kind] == 0 {
			continue
		}
		h.metrics.emit([]dimension{{name: clientEventKindDimension, value: string(kind)}}, []metric{
			{name: metricClientEvents, unit: unitCount, value: float64(received[kind])},
			{name: metricClientEventsUnwritten, unit: unitCount, value: float64(unwritten[kind])},
		}, nil)
	}
}

// NOTE: só os avisos desta lista escrevem linha de log além da medida.
var clientMeasureLogMessages = map[clientEventKind]string{
	simulationVerifiedEvent: "client_simulation_verified",
	recheckBlockedEvent:     "client_recheck_blocked",
}

// observe mede cada aviso dentro do teto, sem juntar os iguais, e conta por tipo
// os que passaram dele. A linha de log da simulação verificada e a da releitura
// barrada contam no mesmo teto, e não no dos erros, para não calá-los.
func (h clientEventRoutes) observe(ctx context.Context, report clientEventReport, observations []clientEvent, recorded int) {
	for _, event := range observations[:recorded] {
		if message, logged := clientMeasureLogMessages[event.Kind]; logged {
			slog.InfoContext(ctx, message, report.logAttributes(event)...)
		}
		h.observeOne(event)
	}
	unrecorded := countByKind(observations[recorded:])
	for _, kind := range clientMeasureKinds {
		if unrecorded[kind] == 0 {
			continue
		}
		h.metrics.emit([]dimension{{name: clientEventKindDimension, value: string(kind)}}, []metric{
			{name: metricClientMeasuresUnrecorded, unit: unitCount, value: float64(unrecorded[kind])},
		}, nil)
	}
}

func (h clientEventRoutes) observeOne(event clientEvent) {
	route := dimension{name: clientRouteDimension, value: event.Route}
	switch event.Kind {
	case webVitalEvent:
		h.metrics.emit([]dimension{route, {name: clientVitalDimension, value: event.Name}},
			[]metric{{name: metricClientWebVital, unit: webVitalUnit(event.Name), value: *event.Value}}, nil)
	case screenReadyEvent:
		h.metrics.emit([]dimension{route},
			[]metric{{name: metricClientScreenReady, unit: unitMilliseconds, value: float64(*event.DurationMs)}}, nil)
	case actionAbandonedEvent:
		h.metrics.emit(
			[]dimension{{name: clientActionDimension, value: event.Action}, {name: clientReasonDimension, value: event.Reason}},
			[]metric{{name: metricClientActionAbandoned, unit: unitCount, value: 1}},
			map[string]string{"route": event.Route, "durationMs": strconv.FormatInt(*event.DurationMs, 10)})
	case simulationVerifiedEvent:
		h.metrics.emit(
			[]dimension{{name: clientBoundaryDimension, value: event.Boundary}, {name: clientOriginDimension, value: event.Origin}},
			[]metric{{name: metricClientSimulationVerified, unit: unitMilliseconds, value: float64(*event.DurationMs)}},
			map[string]string{"route": event.Route})
	case recheckBlockedEvent:
		h.metrics.emit(
			[]dimension{{name: clientStageDimension, value: event.Stage}, {name: clientReasonDimension, value: event.Reason}},
			[]metric{{name: metricClientRecheckBlocked, unit: unitCount, value: 1}},
			map[string]string{"route": event.Route})
	}
}

// WHY: o CLS é uma razão sem unidade; o LCP e o INP são tempo.
func webVitalUnit(name string) metricUnit {
	if name == "CLS" {
		return unitNone
	}
	return unitMilliseconds
}

func countByKind(events []clientEvent) map[clientEventKind]int {
	counted := map[clientEventKind]int{}
	for _, event := range events {
		counted[event.Kind]++
	}
	return counted
}
