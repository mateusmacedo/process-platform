package main

import (
	"errors"
	"fmt"
	"log/slog"
	"net/http"

	"apps/backend/backoffice-bff/internal/core"
)

type authHandlers struct {
	sessions *core.Sessions
	cookies  cookies
}

// WHY: resposta de sessão não pode ficar guardada em navegador nem em
// intermediário.
func withoutCaching(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("cache-control", "no-store")
		next(w, r)
	}
}

type sessionResponse struct {
	User               sessionUser        `json:"user"`
	PlatformAdmin      bool               `json:"platformAdmin"`
	Workspaces         []sessionWorkspace `json:"workspaces"`
	RecentWorkspaceIDs []string           `json:"recentWorkspaceIds"`
}

type sessionUser struct {
	DisplayName string `json:"displayName"`
	Email       string `json:"email"`
	PersonID    string `json:"personId"`
}

type sessionWorkspace struct {
	ID          string   `json:"id"`
	Name        string   `json:"name"`
	Permissions []string `json:"permissions"`
}

// WHY: sem a resposta da API de autorização, o BFF responde que ela está
// indisponível em vez de uma sessão sem permissões, que o painel leria como
// "pessoa sem nenhum workspace". Os cookies renovados são gravados antes, para
// a sessão seguir válida na tentativa seguinte.
func (h authHandlers) session(w http.ResponseWriter, r *http.Request) {
	current, err := h.sessions.Current(r.Context(), h.cookies.sessionTokens(r))
	if errors.Is(err, core.ErrUnauthenticated) {
		refuseEndedSession(w, r, h.cookies, err)
		return
	}
	if err != nil {
		slog.ErrorContext(r.Context(), "session_check_failed", "error", err)
		writeError(w, r, http.StatusBadGateway, "identity_unavailable", "Não foi possível verificar a sessão agora")
		return
	}

	if current.Renewed != nil {
		h.cookies.setSession(w, *current.Renewed)
	}
	if current.AuthorizationError != nil {
		slog.ErrorContext(r.Context(), "authorization_lookup_failed", "error", current.AuthorizationError)
		writeError(w, r, http.StatusBadGateway, "authorization_unavailable", "Não foi possível carregar as permissões agora")
		return
	}
	writeJSON(w, r, http.StatusOK, sessionResponse{
		User: sessionUser{
			DisplayName: displayName(current.Profile),
			Email:       current.Profile.Email,
			PersonID:    current.Authorization.PersonID,
		},
		PlatformAdmin:      current.Authorization.PlatformAdmin,
		Workspaces:         workspacesOf(current.Authorization),
		RecentWorkspaceIDs: recentWorkspaceIDsOf(current.Authorization),
	})
}

// NOTE: a lista nunca é nula, para o painel receber `[]` de quem ainda não abriu
// nenhum workspace.
func recentWorkspaceIDsOf(authorization core.Authorization) []string {
	if authorization.RecentWorkspaceIDs == nil {
		return []string{}
	}
	return authorization.RecentWorkspaceIDs
}

// NOTE: a lista nunca é nula, para o painel receber `[]` de quem não participa
// de nenhum workspace.
func workspacesOf(authorization core.Authorization) []sessionWorkspace {
	workspaces := make([]sessionWorkspace, 0, len(authorization.Workspaces))
	for _, workspace := range authorization.Workspaces {
		workspaces = append(workspaces, sessionWorkspace{
			ID:          workspace.ID,
			Name:        workspace.Name,
			Permissions: permissionsOf(workspace),
		})
	}
	return workspaces
}

func permissionsOf(workspace core.WorkspaceAccess) []string {
	if workspace.Permissions == nil {
		return []string{}
	}
	return workspace.Permissions
}

func displayName(profile core.Profile) string {
	if profile.Name != "" {
		return profile.Name
	}
	return profile.Email
}

// logout encerra a sessão no provedor e neste navegador.
//
// NOTE: os cookies são apagados mesmo quando o provedor falha.
func (h authHandlers) logout(w http.ResponseWriter, r *http.Request) {
	err := h.sessions.End(r.Context(), h.cookies.value(r, refreshCookie))
	h.cookies.clearSession(w)
	if err != nil {
		slog.WarnContext(r.Context(), "refresh_token_revoke_failed", "error", err)
	}
	w.WriteHeader(http.StatusNoContent)
}

// refuseEndedSession responde a quem não tem sessão válida e apaga os cookies.
//
// NOTE: a renovação recusada pelo provedor é o fim normal de uma sessão, e por
// isso sai em INFO; quem chega sem cookie não gera linha.
func refuseEndedSession(w http.ResponseWriter, r *http.Request, sessionCookies cookies, err error) {
	if errors.Is(err, core.ErrRenewalRefused) {
		slog.InfoContext(r.Context(), "session_renewal_refused", "error", err)
	}
	sessionCookies.clearSession(w)
	writeError(w, r, http.StatusUnauthorized, "unauthenticated", "Sessão ausente ou expirada")
}

// WHY: o cookie de sessão vai sozinho em qualquer requisição do navegador; a
// proteção da biblioteca padrão recusa a requisição que muda estado vinda de
// outro site. A origem do painel é declarada porque a borda pode trocar o `Host`
// que o navegador usou.
func crossOriginProtection(publicBaseURL string) (*http.CrossOriginProtection, error) {
	protection := http.NewCrossOriginProtection()
	if err := protection.AddTrustedOrigin(publicBaseURL); err != nil {
		return nil, fmt.Errorf("origem do painel inválida: %w", err)
	}
	protection.SetDenyHandler(http.HandlerFunc(denyCrossOrigin))
	return protection, nil
}

func denyCrossOrigin(w http.ResponseWriter, r *http.Request) {
	writeError(w, r, http.StatusForbidden, "forbidden", "Origem não permitida")
}
