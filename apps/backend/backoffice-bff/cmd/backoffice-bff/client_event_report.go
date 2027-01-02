package main

import (
	"regexp"
	"slices"
)

type clientEventKind string

const (
	screenErrorEvent   clientEventKind = "screen_error"
	scriptErrorEvent   clientEventKind = "script_error"
	requestFailedEvent clientEventKind = "request_failed"

	webVitalEvent        clientEventKind = "web_vital"
	screenReadyEvent     clientEventKind = "screen_ready"
	actionAbandonedEvent clientEventKind = "action_abandoned"

	simulationVerifiedEvent clientEventKind = "simulation_verified"
	recheckBlockedEvent     clientEventKind = "recheck_blocked"
)

var clientEventKinds = []clientEventKind{screenErrorEvent, scriptErrorEvent, requestFailedEvent}

var clientMeasureKinds = []clientEventKind{webVitalEvent, screenReadyEvent, actionAbandonedEvent, simulationVerifiedEvent,
	recheckBlockedEvent}

const (
	maxClientEventsPerReport   = 10
	maxClientEventRouteLength  = 120
	maxClientRequestDurationMs = 600_000
	maxClientLayoutShift       = 10
	layoutShiftVital           = "CLS"
)

// WHY: os formatos só aceitam o que o painel escreve no próprio código (modelo de
// rota, nome de classe de erro, resumo do Next); um id, um texto de tela ou um
// valor de campo não cabe neles, e o log não vira caminho para dado sensível.
var (
	clientRoutePattern      = regexp.MustCompile(`^/([a-z][a-z-]*(/[a-z][a-z-]*)*)?$`)
	clientAPIRoutePattern   = regexp.MustCompile(`^(/([a-z][a-z0-9-]*|\{id\}))+$`)
	clientErrorNamePattern  = regexp.MustCompile(`^[A-Za-z][A-Za-z0-9]{0,63}$`)
	clientDigestPattern     = regexp.MustCompile(`^[A-Za-z0-9@_-]{1,64}$`)
	clientAppVersionPattern = regexp.MustCompile(`^[A-Za-z0-9._+-]{1,64}$`)
)

var (
	clientRequestMethods = map[string]bool{"GET": true, "POST": true, "PUT": true, "PATCH": true, "DELETE": true}
	clientFailureReasons = map[string]bool{"network": true, "timeout": true}
	clientWebVitalNames  = map[string]bool{"LCP": true, "INP": true, "CLS": true}
	clientAbandonReasons = map[string]bool{"closed": true, "navigated": true, "unloaded": true, "failed": true}
)

// WHY: a fronteira (se a linha no limite bateu) e a origem (de onde a verificação
// partiu) viram dimensão de medida; são listas fechadas, sem valor nem expressão
// da regra testada.
var (
	clientBoundaries          = map[string]bool{"matched": true, "diverged": true}
	clientVerificationOrigins = map[string]bool{"assisted": true, "manual": true}
)

// WHY: a etapa (a inserção ou a conclusão que a releitura impediu) e o motivo
// viram dimensão de medida; são listas fechadas, sem tarefa, cartão, campo nem
// texto.
var (
	clientRecheckStages  = map[string]bool{"insert": true, "complete": true}
	clientRecheckReasons = map[string]bool{
		"assistance_disabled": true, "permission_lost": true, "task_changed": true,
		"session_unavailable": true, "read_failed": true,
	}
)

// WHY: a rota vira dimensão de medida, e o formato não basta: cada valor novo é
// uma série na CloudWatch. A lista é a das telas do painel (`routeTitles`, em
// layout/routes.ts) mais a rota que ele manda quando não conhece a tela.
var clientMeasuredRoutes = map[string]bool{
	"/": true, "/quadro": true, "/quadro/automacoes": true,
	"/processos": true, "/processos/execucao": true, "/processos/tarefas": true,
	"/processos/intervencoes": true, "/processos/migracoes": true,
	"/administracao/espacos": true, "/administracao/espacos/espaco": true,
	"/administracao/conexoes": true, "/administracao/parceiros": true,
	"/administracao/integracoes": true, "/administracao/pessoas": true,
	"/perfil": true, "/sem-acesso": true, "/desconhecida": true,
}

// WHY: a ação vira dimensão de medida; a lista é fechada e repetida no painel.
var clientActions = map[string]bool{
	"create_process": true, "instruct_process": true, "publish_version": true, "create_connection": true,
	"create_partner": true, "start_run": true, "decide_task": true, "resolve_incident": true,
	"invite_person": true, "create_workspace": true, "create_role": true, "create_card": true,
	"verify_rule": true,
}

// clientEventReport é o corpo do relato: os eventos de um envio, com o workspace
// ativo e a versão do painel, que valem para todos.
type clientEventReport struct {
	AppVersion  string        `json:"appVersion"`
	WorkspaceID string        `json:"workspaceId"`
	Events      []clientEvent `json:"events"`
}

// clientEvent é o que o navegador viu. O nome do erro e o resumo são do erro de
// tela e do de script; o método e a rota da API, do pedido que não chegou ao BFF;
// o nome e o valor, do web vital; a ação, do abandono; a fronteira e a origem, da
// simulação verificada; a etapa, da releitura barrada. O motivo é do pedido, do
// abandono e da releitura barrada, e a duração, do pedido, do abandono, da tela
// pronta e da simulação verificada.
type clientEvent struct {
	Kind       clientEventKind `json:"kind"`
	Route      string          `json:"route"`
	ErrorName  string          `json:"errorName"`
	Digest     string          `json:"digest"`
	Method     string          `json:"method"`
	APIRoute   string          `json:"apiRoute"`
	Reason     string          `json:"reason"`
	DurationMs *int64          `json:"durationMs"`
	Name       string          `json:"name"`
	Value      *float64        `json:"value"`
	Action     string          `json:"action"`
	Boundary   string          `json:"boundary"`
	Origin     string          `json:"origin"`
	Stage      string          `json:"stage"`
}

func (e clientEvent) isMeasure() bool { return slices.Contains(clientMeasureKinds, e.Kind) }

func (r clientEventReport) valid() bool {
	if !clientAppVersionPattern.MatchString(r.AppVersion) || r.WorkspaceID != "" && !validIdentifier(r.WorkspaceID) {
		return false
	}
	if len(r.Events) == 0 || len(r.Events) > maxClientEventsPerReport {
		return false
	}
	for _, event := range r.Events {
		if !event.valid() {
			return false
		}
	}
	return true
}

func (e clientEvent) valid() bool {
	if len(e.Route) > maxClientEventRouteLength || !clientRoutePattern.MatchString(e.Route) {
		return false
	}
	if e.Kind != simulationVerifiedEvent && e.hasVerificationFields() {
		return false
	}
	if e.Kind != recheckBlockedEvent && e.Stage != "" {
		return false
	}
	switch e.Kind {
	case screenErrorEvent, scriptErrorEvent:
		return e.describesError() && !e.hasRequestFields() && !e.hasMeasureFields()
	case requestFailedEvent:
		return e.describesRequest() && !e.hasErrorFields() && !e.hasMeasureFields()
	case webVitalEvent, screenReadyEvent, actionAbandonedEvent, simulationVerifiedEvent, recheckBlockedEvent:
		return clientMeasuredRoutes[e.Route] && !e.hasErrorFields() && !e.hasRequestTarget() && e.describesMeasure()
	default:
		return false
	}
}

// NOTE: o CLS é uma pontuação sem unidade, ruim acima de 0,25; o LCP e o INP
// são milissegundos.
func maxWebVital(name string) float64 {
	if name == layoutShiftVital {
		return maxClientLayoutShift
	}
	return maxClientRequestDurationMs
}

func (e clientEvent) describesMeasure() bool {
	switch e.Kind {
	case webVitalEvent:
		return clientWebVitalNames[e.Name] && e.Value != nil && *e.Value >= 0 && *e.Value <= maxWebVital(e.Name) &&
			e.Action == "" && e.Reason == "" && e.DurationMs == nil
	case screenReadyEvent:
		return e.hasValidDuration() && !e.hasMeasureFields() && e.Reason == ""
	case simulationVerifiedEvent:
		return clientBoundaries[e.Boundary] && clientVerificationOrigins[e.Origin] &&
			e.hasValidDuration() && !e.hasMeasureFields() && e.Reason == ""
	case recheckBlockedEvent:
		return clientRecheckStages[e.Stage] && clientRecheckReasons[e.Reason] &&
			e.DurationMs == nil && !e.hasMeasureFields()
	default:
		return clientActions[e.Action] && clientAbandonReasons[e.Reason] && e.hasValidDuration() &&
			e.Name == "" && e.Value == nil
	}
}

func (e clientEvent) describesError() bool {
	return clientErrorNamePattern.MatchString(e.ErrorName) && (e.Digest == "" || clientDigestPattern.MatchString(e.Digest))
}

func (e clientEvent) hasRequestFields() bool {
	return e.hasRequestTarget() || e.Reason != "" || e.DurationMs != nil
}

func (e clientEvent) hasRequestTarget() bool { return e.Method != "" || e.APIRoute != "" }

func (e clientEvent) hasErrorFields() bool { return e.ErrorName != "" || e.Digest != "" }

func (e clientEvent) hasMeasureFields() bool { return e.Name != "" || e.Value != nil || e.Action != "" }

func (e clientEvent) hasVerificationFields() bool { return e.Boundary != "" || e.Origin != "" }

func (e clientEvent) hasValidDuration() bool {
	return e.DurationMs != nil && *e.DurationMs >= 0 && *e.DurationMs <= maxClientRequestDurationMs
}

func (e clientEvent) describesRequest() bool {
	return clientRequestMethods[e.Method] && clientFailureReasons[e.Reason] &&
		len(e.APIRoute) <= maxClientEventRouteLength && clientAPIRoutePattern.MatchString(e.APIRoute) &&
		e.hasValidDuration()
}

// logAttributes são os campos da linha do evento, só os que o tipo dele tem.
func (r clientEventReport) logAttributes(event clientEvent) []any {
	attributes := []any{"kind", string(event.Kind), "route", event.Route, "appVersion", r.AppVersion}
	if r.WorkspaceID != "" {
		attributes = append(attributes, "workspaceId", r.WorkspaceID)
	}
	if event.Kind == requestFailedEvent {
		return append(attributes, "method", event.Method, "apiRoute", event.APIRoute,
			"reason", event.Reason, "durationMs", *event.DurationMs)
	}
	if event.Kind == simulationVerifiedEvent {
		return append(attributes, "boundary", event.Boundary, "origin", event.Origin,
			"durationMs", *event.DurationMs)
	}
	if event.Kind == recheckBlockedEvent {
		return append(attributes, "stage", event.Stage, "reason", event.Reason)
	}
	attributes = append(attributes, "errorName", event.ErrorName)
	if event.Digest != "" {
		attributes = append(attributes, "digest", event.Digest)
	}
	return attributes
}
