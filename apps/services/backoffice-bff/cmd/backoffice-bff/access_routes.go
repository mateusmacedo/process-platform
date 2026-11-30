package main

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"strings"

	"apps/services/backoffice-bff/internal/access"
	"apps/services/backoffice-bff/internal/core"
)

// NOTE: o painel chama o access pela própria origem, em /access/<caminho do
// access>. Só as rotas abaixo passam: o BFF não é um proxy aberto.
var accessRoutePatterns = []string{
	"GET /access/permissions",
	"GET /access/people",
	"GET /access/workspaces",
	"POST /access/workspaces",
	"GET /access/workspaces/{id}",
	"POST /access/workspaces/{id}/roles",
	"PUT /access/workspaces/{id}/roles/{roleId}",
	"PUT /access/workspaces/{id}/members/{personId}",
	"DELETE /access/workspaces/{id}/members/{personId}",
}

const accessPrefix = "/access"

// WHY: o corpo vai para outro serviço; o teto impede que um pedido grande
// ocupe a memória da função.
const maxRequestBodyBytes = 64 << 10

type relayer interface {
	Relay(ctx context.Context, accessToken string, call access.Call) (access.Reply, error)
}

type accessHandlers struct {
	sessions *core.Sessions
	cookies  cookies
	relay    relayer
}

// relayToAccess traduz a chamada do painel para o access com o Bearer de quem
// está logado e devolve a resposta como veio: o status e o `code` de erro são
// do access, que é quem decide a permissão (rule services-bff).
func (h accessHandlers) relayToAccess(w http.ResponseWriter, r *http.Request) {
	call, ok := callFrom(w, r)
	if !ok {
		return
	}
	var reply access.Reply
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
		slog.ErrorContext(r.Context(), "access_relay_failed", "method", r.Method, "route", routeOf(r), "error", err)
		writeError(w, r, http.StatusBadGateway, "access_unavailable", "Não foi possível falar com o serviço de acesso agora")
		return
	}
	writeReply(w, reply)
}

func callFrom(w http.ResponseWriter, r *http.Request) (access.Call, bool) {
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, maxRequestBodyBytes))
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		writeError(w, r, http.StatusRequestEntityTooLarge, "payload_too_large", "O pedido é grande demais")
		return access.Call{}, false
	}
	if err != nil {
		writeError(w, r, http.StatusBadRequest, "invalid_input", "Não foi possível ler o pedido")
		return access.Call{}, false
	}
	return access.Call{
		Method: r.Method,
		Path:   strings.TrimPrefix(r.URL.EscapedPath(), accessPrefix),
		Query:  r.URL.RawQuery,
		Body:   body,
	}, true
}

// WHY: a falha de escrita é o cliente que desistiu; o status já foi enviado.
func writeReply(w http.ResponseWriter, reply access.Reply) {
	if reply.ContentType != "" {
		w.Header().Set("content-type", reply.ContentType)
	}
	w.WriteHeader(reply.Status)
	_, _ = w.Write(reply.Body)
}
