package main

import (
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"net/url"

	"apps/backend/backoffice-bff/internal/core"
)

type authHandlers struct {
	sessions      *core.Sessions
	cookies       cookies
	publicBaseURL string
}

// NOTE: motivos que o painel recebe em /entrar?erro=<motivo> quando o login
// falha.
const (
	reasonUnavailable = "indisponivel"
	reasonInvalid     = "invalido"
	reasonDenied      = "negado"
)

// WHY: resposta de sessão não pode ficar guardada em navegador nem em
// intermediário.
func withoutCaching(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("cache-control", "no-store")
		next(w, r)
	}
}

func (h authHandlers) redirectToPanel(w http.ResponseWriter, r *http.Request, path string) {
	http.Redirect(w, r, h.publicBaseURL+path, http.StatusFound)
}

func (h authHandlers) redirectToSignIn(w http.ResponseWriter, r *http.Request, reason string) {
	h.redirectToPanel(w, r, signedOutPath+"?erro="+url.QueryEscape(reason))
}

// login grava a tentativa no navegador e manda a pessoa para a página do
// provedor.
func (h authHandlers) login(w http.ResponseWriter, r *http.Request) {
	start, err := h.sessions.StartLogin(r.Context(), r.URL.Query().Get("returnTo"))
	if err == nil {
		err = h.cookies.setLoginAttempt(w, start.Attempt)
	}
	if err != nil {
		slog.ErrorContext(r.Context(), "login_start_failed", "error", err)
		h.redirectToSignIn(w, r, reasonUnavailable)
		return
	}
	http.Redirect(w, r, start.RedirectURL, http.StatusFound)
}

// callback troca o código devolvido pelo provedor pelos tokens e grava a
// sessão.
//
// NOTE: o valor do parâmetro `error` vem da URL e não vai para o log.
func (h authHandlers) callback(w http.ResponseWriter, r *http.Request) {
	query := r.URL.Query()
	attempt := h.cookies.consumeLoginAttempt(w, r)

	if query.Get("error") != "" {
		slog.WarnContext(r.Context(), "login_denied_by_provider")
		h.redirectToSignIn(w, r, reasonDenied)
		return
	}

	result, err := h.sessions.CompleteLogin(r.Context(), core.LoginReturn{
		Attempt: attempt,
		State:   query.Get("state"),
		Code:    query.Get("code"),
	})
	if errors.Is(err, core.ErrInvalidLogin) {
		slog.WarnContext(r.Context(), "login_return_rejected", "error", err)
		h.redirectToSignIn(w, r, reasonInvalid)
		return
	}
	if err != nil {
		slog.ErrorContext(r.Context(), "login_exchange_failed", "error", err)
		h.redirectToSignIn(w, r, reasonUnavailable)
		return
	}

	h.cookies.setSession(w, result.Tokens)
	h.redirectToPanel(w, r, result.ReturnTo)
}

type sessionResponse struct {
	User          sessionUser        `json:"user"`
	PlatformAdmin bool               `json:"platformAdmin"`
	Workspaces    []sessionWorkspace `json:"workspaces"`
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
		h.cookies.clearSession(w)
		writeError(w, r, http.StatusUnauthorized, "unauthenticated", "Sessão ausente ou expirada")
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
		PlatformAdmin: current.Authorization.PlatformAdmin,
		Workspaces:    workspacesOf(current.Authorization),
	})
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

type logoutResponse struct {
	LogoutURL string `json:"logoutUrl"`
}

// logout encerra a sessão e devolve o endereço de sair do provedor, para o
// painel navegar até ele.
//
// NOTE: a sessão local é encerrada mesmo quando o provedor falha; sem o
// endereço dele, o painel volta para a tela de entrar.
func (h authHandlers) logout(w http.ResponseWriter, r *http.Request) {
	end, err := h.sessions.End(r.Context(), h.cookies.value(r, refreshCookie))
	h.cookies.clearSession(w)
	if end.RevokeError != nil {
		slog.WarnContext(r.Context(), "refresh_token_revoke_failed", "error", end.RevokeError)
	}
	if err != nil {
		slog.ErrorContext(r.Context(), "provider_logout_url_failed", "error", err)
		writeJSON(w, r, http.StatusOK, logoutResponse{LogoutURL: h.publicBaseURL + signedOutPath})
		return
	}
	writeJSON(w, r, http.StatusOK, logoutResponse{LogoutURL: end.LogoutURL})
}

// WHY: o cookie de sessão vai sozinho em qualquer requisição do navegador; a
// proteção da biblioteca padrão recusa a requisição que muda estado vinda de
// outro site. A origem do painel é declarada porque, atrás do rewrite ou da
// borda, o `Host` que chega aqui não é o que o navegador usou.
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
