package main

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"strings"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

type relayer interface {
	Relay(ctx context.Context, accessToken string, call relay.Call) (relay.Reply, error)
}

// NOTE: o prefixo por onde o painel chega aos serviços de domínio de um
// workspace (board, process, run e task); cada serviço é dono dos seus
// recursos, e a lista de rotas de cada um decide o que passa.
const panelAPIPrefix = "/panel-api"

// unavailableReply é o que o painel recebe, e o evento que vai para o log,
// quando o serviço não responde.
type unavailableReply struct {
	code     string
	message  string
	logEvent string
}

// relayRoutes leva as rotas de um prefixo do BFF a um serviço de domínio, sem
// o prefixo, com o Bearer de quem está logado. Só as rotas da lista passam: o
// BFF não é um proxy aberto.
type relayRoutes struct {
	prefix          string
	patterns        []string
	maxRequestBytes int64
	unavailable     unavailableReply
	sessions        *core.Sessions
	cookies         cookies
	relay           relayer
}

func (h relayRoutes) register(mux *http.ServeMux) {
	for _, pattern := range h.patterns {
		mux.HandleFunc(pattern, withoutCaching(h.serve))
	}
}

func (h relayRoutes) pathPrefix() string { return h.prefix }

// serve devolve a resposta do serviço como veio: o status e o `code` de erro
// são dele, que é quem decide a regra e a permissão (rule services-bff).
func (h relayRoutes) serve(w http.ResponseWriter, r *http.Request) {
	call, ok := h.callFrom(w, r)
	if !ok {
		return
	}
	var reply relay.Reply
	renewed, err := h.sessions.WithAccessToken(r.Context(), h.cookies.sessionTokens(r), func(accessToken string) error {
		var relayErr error
		reply, relayErr = h.relay.Relay(r.Context(), accessToken, call)
		return relayErr
	})
	if renewed != nil {
		h.cookies.setSession(w, *renewed)
	}
	if errors.Is(err, core.ErrUnauthenticated) {
		h.cookies.clearSession(w)
		writeError(w, r, http.StatusUnauthorized, "unauthenticated", "Sessão ausente ou expirada")
		return
	}
	if err != nil {
		slog.ErrorContext(r.Context(), h.unavailable.logEvent, "method", r.Method, "route", routeOf(r), "error", err)
		writeError(w, r, http.StatusBadGateway, h.unavailable.code, h.unavailable.message)
		return
	}
	recordRefusal(r, reply.Status, reply.ErrorCode())
	h.writeReply(w, reply)
}

func (h relayRoutes) callFrom(w http.ResponseWriter, r *http.Request) (relay.Call, bool) {
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, h.maxRequestBytes))
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		writeError(w, r, http.StatusRequestEntityTooLarge, "payload_too_large", "O pedido é grande demais")
		return relay.Call{}, false
	}
	if err != nil {
		writeError(w, r, http.StatusBadRequest, "invalid_input", "Não foi possível ler o pedido")
		return relay.Call{}, false
	}
	return relay.Call{
		Method: r.Method,
		Path:   strings.TrimPrefix(r.URL.EscapedPath(), h.prefix),
		Query:  r.URL.RawQuery,
		Header: r.Header,
		Body:   body,
	}, true
}

// WHY: o Location chega com o caminho dentro do serviço, e o painel só alcança
// o serviço pelo prefixo do BFF. A falha de escrita é o cliente que desistiu;
// o status já foi enviado.
func (h relayRoutes) writeReply(w http.ResponseWriter, reply relay.Reply) {
	for name, values := range reply.Header {
		w.Header()[name] = values
	}
	if location := reply.Header.Get("Location"); location != "" {
		w.Header().Set("Location", h.prefix+location)
	}
	w.WriteHeader(reply.Status)
	_, _ = w.Write(reply.Body)
}
