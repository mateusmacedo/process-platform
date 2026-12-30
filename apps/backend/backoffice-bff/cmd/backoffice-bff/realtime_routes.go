package main

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"errors"
	"log/slog"
	"net/http"
	"strings"
	"sync/atomic"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: a rota do canal de tempo real do painel; o contrato dela é o OpenAPI do
// BFF (openapi/openapi.yaml).
const realtimeStreamPath = panelAPIPrefix + "/v1/realtime/stream"

var realtimeRoutePatterns = []string{"GET " + realtimeStreamPath}

// realtimeRoutes serve o canal de tempo real (ADR 0045): lê o registro de
// mudanças dos donos com o Bearer de quem está logado, filtra pelos recursos
// da tela e avisa por Server-Sent Events. Não guarda nada entre conexões.
type realtimeRoutes struct {
	sessions *core.Sessions
	cookies  cookies
	logs     map[core.ChangeOwner]core.ChangeLog
	meter    realtimeMeter
}

func realtimeChannel(sessions *core.Sessions, sessionCookies cookies, logs map[core.ChangeOwner]core.ChangeLog, metrics *metricsWriter) realtimeRoutes {
	return realtimeRoutes{sessions: sessions, cookies: sessionCookies, logs: logs, meter: newRealtimeMeter(metrics)}
}

func (h realtimeRoutes) register(mux *http.ServeMux) {
	for _, pattern := range realtimeRoutePatterns {
		mux.HandleFunc(pattern, h.stream)
	}
}

func (h realtimeRoutes) pathPrefix() string { return panelAPIPrefix }

// stream abre o canal, avisa até o fluxo terminar e registra por que ele
// terminou; o EventSource reconecta sozinho, com o Last-Event-ID.
func (h realtimeRoutes) stream(w http.ResponseWriter, r *http.Request) {
	subscription, ok := parseSubscription(r)
	if !ok {
		writeError(w, r, http.StatusBadRequest, "invalid_input", "Parâmetros do canal de tempo real inválidos")
		return
	}
	recordWorkspace(r, subscription.workspaceID)
	ctx, cancel := context.WithTimeoutCause(r.Context(), realtimeMaxAge, errRealtimeMaxAge)
	defer cancel()

	queries := &atomic.Int64{}
	watch := core.NewWatch(countingQueries(h.logs, queries), subscription.workspaceID, subscription.watched, subscription.resumeFrom)
	start, ok := h.open(ctx, w, r, watch)
	if !ok {
		return
	}
	connection := h.meter.opened(r.Context(), subscription.workspaceID, queries)
	stream := newEventStream(w)
	reason := stream.follow(ctx, watch, start)
	stream.finish()
	slog.InfoContext(r.Context(), "realtime_stream_ended", "reason", string(reason), "events", stream.events)
	connection.closed(reason, stream.events)
}

// WHY: o workspace do canal vem na consulta, e não no caminho; gravado como
// valor do caminho, ele sai na linha do pedido (logRequest) como nas rotas de
// repasse.
func recordWorkspace(r *http.Request, workspaceID string) {
	r.SetPathValue("workspaceId", workspaceID)
}

// streamStart é o que a abertura entrega ao fluxo: a primeira rodada e o
// access token, renovado ou não, que vale até o fim da conexão.
type streamStart struct {
	opening     core.Round
	accessToken string
}

// WHY: a sessão é conferida e renovada antes do primeiro byte, quando ainda dá
// para gravar cookie; a primeira rodada aos donos é a chamada que confere o
// token. Depois do primeiro byte, um 401 só encerra o fluxo, e a reconexão
// renova aqui.
func (h realtimeRoutes) open(ctx context.Context, w http.ResponseWriter, r *http.Request, watch *core.Watch) (streamStart, bool) {
	var start streamStart
	renewed, err := h.sessions.WithAccessToken(ctx, h.cookies.sessionTokens(r), func(accessToken string) error {
		opening, openErr := watch.Open(ctx, accessToken)
		start = streamStart{opening: opening, accessToken: accessToken}
		return openErr
	})
	switch {
	case errors.Is(err, core.ErrUnauthenticated):
		refuseEndedSession(w, r, h.cookies, err)
		return streamStart{}, false
	case ctx.Err() != nil:
		return streamStart{}, false
	case err != nil:
		slog.ErrorContext(r.Context(), "realtime_session_check_failed", "error", err)
		writeError(w, r, http.StatusBadGateway, "identity_unavailable", "Não foi possível verificar a sessão agora")
		return streamStart{}, false
	}
	if renewed != nil {
		h.cookies.setSession(w, *renewed)
	}
	return start, true
}

type subscription struct {
	workspaceID string
	watched     []core.WatchedResource
	resumeFrom  map[core.ChangeOwner]string
}

const (
	maxWatchedResources = 20
	maxIdentifierLength = 128
	myTasksResource     = "tasks:mine"
	suggestionsResource = "suggestions"
)

var watchedKinds = map[string]core.WatchedKind{
	"board": core.WatchedBoard,
	"card":  core.WatchedCard,
	"run":   core.WatchedRun,
}

// NOTE: o Last-Event-ID inválido vale como ausente: a conexão começa do fim
// dos registros, sem erro para o painel.
func parseSubscription(r *http.Request) (subscription, bool) {
	query := r.URL.Query()
	workspaces := query["workspaceId"]
	if len(workspaces) != 1 || !validIdentifier(workspaces[0]) {
		return subscription{}, false
	}
	watched, ok := parseWatched(query["resource"])
	if !ok {
		return subscription{}, false
	}
	return subscription{
		workspaceID: workspaces[0],
		watched:     watched,
		resumeFrom:  decodeResumePoint(r.Header.Get("Last-Event-ID")),
	}, true
}

func parseWatched(resources []string) ([]core.WatchedResource, bool) {
	if len(resources) == 0 || len(resources) > maxWatchedResources {
		return nil, false
	}
	watched := make([]core.WatchedResource, 0, len(resources))
	for _, resource := range resources {
		parsed, ok := parseResource(resource)
		if !ok {
			return nil, false
		}
		watched = append(watched, parsed)
	}
	return watched, true
}

func parseResource(resource string) (core.WatchedResource, bool) {
	if resource == myTasksResource {
		return core.WatchedResource{Kind: core.WatchedMyTasks}, true
	}
	if resource == suggestionsResource {
		return core.WatchedResource{Kind: core.WatchedSuggestions}, true
	}
	kindName, id, _ := strings.Cut(resource, ":")
	kind, known := watchedKinds[kindName]
	if !known || !validIdentifier(id) {
		return core.WatchedResource{}, false
	}
	return core.WatchedResource{Kind: kind, ID: id}, true
}

// WHY: o workspaceId vai no caminho da consulta ao dono; os caracteres não
// reservados da RFC 3986 não mudam o caminho, e "." e ".." mudariam.
func validIdentifier(text string) bool {
	if text == "" || len(text) > maxIdentifierLength || text == "." || text == ".." {
		return false
	}
	for _, char := range text {
		if !isUnreserved(char) {
			return false
		}
	}
	return true
}

func isUnreserved(char rune) bool {
	isLetter := 'a' <= char && char <= 'z' || 'A' <= char && char <= 'Z'
	isDigit := '0' <= char && char <= '9'
	return isLetter || isDigit || strings.ContainsRune("-._~", char)
}

// WHY: o cursor de cada dono é opaco para o BFF e cresce com o registro; o teto
// impede que um Last-Event-ID forjado vire uma consulta enorme a cada dono.
const (
	maxResumePointLength = 4096
	maxOwnerCursorLength = 512
)

// encodeResumePoint monta o id dos eventos: base64url do JSON com o cursor de
// cada dono, opaco para o painel, que o devolve no Last-Event-ID.
//
// NOTE: um mapa de texto para texto sempre vira JSON; o erro do Marshal não
// acontece.
func encodeResumePoint(cursors map[core.ChangeOwner]string) string {
	encoded, _ := json.Marshal(cursors)
	return base64.RawURLEncoding.EncodeToString(encoded)
}

// NOTE: qualquer parte inválida invalida o cursor inteiro, que vale como ausente.
func decodeResumePoint(text string) map[core.ChangeOwner]string {
	if text == "" || len(text) > maxResumePointLength {
		return nil
	}
	decoded, err := base64.RawURLEncoding.DecodeString(text)
	if err != nil {
		return nil
	}
	var named map[string]string
	if err := json.Unmarshal(decoded, &named); err != nil {
		return nil
	}
	cursors := make(map[core.ChangeOwner]string, len(named))
	for name, cursor := range named {
		owner, known := core.ChangeOwnerNamed(name)
		if !known || cursor == "" || len(cursor) > maxOwnerCursorLength {
			return nil
		}
		cursors[owner] = cursor
	}
	return cursors
}
