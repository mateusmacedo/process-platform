package main

import "regexp"

type clientEventKind string

const (
	screenErrorEvent   clientEventKind = "screen_error"
	scriptErrorEvent   clientEventKind = "script_error"
	requestFailedEvent clientEventKind = "request_failed"
)

var clientEventKinds = []clientEventKind{screenErrorEvent, scriptErrorEvent, requestFailedEvent}

const (
	maxClientEventsPerReport   = 10
	maxClientEventRouteLength  = 120
	maxClientRequestDurationMs = 600_000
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
)

// clientEventReport é o corpo do relato: os eventos de um envio, com o workspace
// ativo e a versão do painel, que valem para todos.
type clientEventReport struct {
	AppVersion  string        `json:"appVersion"`
	WorkspaceID string        `json:"workspaceId"`
	Events      []clientEvent `json:"events"`
}

// clientEvent é um erro que o navegador viu. O nome do erro e o resumo são do
// erro de tela e do de script; o método, a rota da API, o motivo e a duração, do
// pedido que não chegou ao BFF.
type clientEvent struct {
	Kind       clientEventKind `json:"kind"`
	Route      string          `json:"route"`
	ErrorName  string          `json:"errorName"`
	Digest     string          `json:"digest"`
	Method     string          `json:"method"`
	APIRoute   string          `json:"apiRoute"`
	Reason     string          `json:"reason"`
	DurationMs *int64          `json:"durationMs"`
}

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
	switch e.Kind {
	case screenErrorEvent, scriptErrorEvent:
		return e.describesError() && !e.hasRequestFields()
	case requestFailedEvent:
		return e.describesRequest() && e.ErrorName == "" && e.Digest == ""
	default:
		return false
	}
}

func (e clientEvent) describesError() bool {
	return clientErrorNamePattern.MatchString(e.ErrorName) && (e.Digest == "" || clientDigestPattern.MatchString(e.Digest))
}

func (e clientEvent) hasRequestFields() bool {
	return e.Method != "" || e.APIRoute != "" || e.Reason != "" || e.DurationMs != nil
}

func (e clientEvent) describesRequest() bool {
	return clientRequestMethods[e.Method] && clientFailureReasons[e.Reason] &&
		len(e.APIRoute) <= maxClientEventRouteLength && clientAPIRoutePattern.MatchString(e.APIRoute) &&
		e.DurationMs != nil && *e.DurationMs >= 0 && *e.DurationMs <= maxClientRequestDurationMs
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
	attributes = append(attributes, "errorName", event.ErrorName)
	if event.Digest != "" {
		attributes = append(attributes, "digest", event.Digest)
	}
	return attributes
}
