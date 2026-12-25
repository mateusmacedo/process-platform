package main

import (
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"net/http"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: a rota do relato de erro do navegador; o contrato dela é o OpenAPI do
// BFF (openapi/openapi.yaml).
const clientEventsPath = panelAPIPrefix + "/v1/client-events"

var clientEventRoutePatterns = []string{"POST " + clientEventsPath}

const maxClientEventsBytes = 4 << 10

// clientEventRoutes recebe do painel os erros que só o navegador viu: a tela que
// quebrou, o script que falhou e o pedido que não chegou ao BFF. Cada um vira uma
// linha de log e entra na medida; nada é guardado nem repassado a outro serviço.
type clientEventRoutes struct {
	sessions *core.Sessions
	cookies  cookies
	metrics  *metricsWriter
	ceiling  *clientEventCeiling
}

func clientEventReports(sessions *core.Sessions, sessionCookies cookies, metrics *metricsWriter) clientEventRoutes {
	return clientEventRoutes{sessions: sessions, cookies: sessionCookies, metrics: metrics, ceiling: newClientEventCeiling()}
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
	written := h.ceiling.take(person, len(report.Events))
	for _, event := range report.Events[:written] {
		slog.WarnContext(r.Context(), "client_event", report.logAttributes(event)...)
	}
	h.measure(report.Events, written)
	w.WriteHeader(http.StatusNoContent)
}

// person devolve quem está logado, com os cookies regravados quando a sessão foi
// renovada.
//
// WHY: o relato só vira log, e por isso basta a identidade; consultar a
// autorização custaria uma chamada ao access por erro de tela.
func (h clientEventRoutes) person(w http.ResponseWriter, r *http.Request) (string, bool) {
	session, err := h.sessions.Identified(r.Context(), h.cookies.sessionTokens(r))
	if errors.Is(err, core.ErrUnauthenticated) {
		h.cookies.clearSession(w)
		writeError(w, r, http.StatusUnauthorized, "unauthenticated", "Sessão ausente ou expirada")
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
	decoder := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxClientEventsBytes))
	decoder.DisallowUnknownFields()
	err := decoder.Decode(&report)
	if err == nil {
		err = requireEndOfBody(decoder)
	}
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		writeError(w, r, http.StatusRequestEntityTooLarge, "payload_too_large", "O relato é grande demais")
		return clientEventReport{}, false
	}
	if err != nil || !report.valid() {
		writeError(w, r, http.StatusBadRequest, "invalid_input", "O relato de erro do navegador é inválido")
		return clientEventReport{}, false
	}
	return report, true
}

var errTrailingContent = errors.New("conteúdo depois do relato")

func requireEndOfBody(decoder *json.Decoder) error {
	_, err := decoder.Token()
	if errors.Is(err, io.EOF) {
		return nil
	}
	if err != nil {
		return err
	}
	return errTrailingContent
}

// Nomes das métricas do relato do navegador.
const (
	metricClientEvents          = "ClientEvents"
	metricClientEventsUnwritten = "ClientEventsUnwritten"
	clientEventKindDimension    = "Kind"
)

// measure conta os eventos do envio por tipo, numa linha por tipo: todos os
// recebidos e, à parte, os que passaram do teto e ficaram sem linha de log.
func (h clientEventRoutes) measure(events []clientEvent, written int) {
	received := map[clientEventKind]int64{}
	unwritten := map[clientEventKind]int64{}
	for index, event := range events {
		received[event.Kind]++
		if index >= written {
			unwritten[event.Kind]++
		}
	}
	for _, kind := range clientEventKinds {
		if received[kind] == 0 {
			continue
		}
		h.metrics.emit([]dimension{{name: clientEventKindDimension, value: string(kind)}}, []metric{
			{name: metricClientEvents, unit: unitCount, value: received[kind]},
			{name: metricClientEventsUnwritten, unit: unitCount, value: unwritten[kind]},
		}, nil)
	}
}
