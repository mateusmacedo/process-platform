package main

import (
	"errors"
	"log/slog"
	"net/http"
	"unicode/utf8"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: as rotas de entrar e de senha; o contrato delas é o OpenAPI do BFF
// (openapi/openapi.yaml).
const (
	authPrefix            = "/auth"
	signInPath            = authPrefix + "/sign-in"
	newPasswordPath       = signInPath + "/new-password"
	passwordResetPath     = authPrefix + "/password-reset"
	passwordResetCodePath = passwordResetPath + "/code"
)

const maxAccessBodyBytes = 8 << 10

// signInMode diz por onde se entra neste ambiente.
type signInMode string

const (
	signInByPanel    signInMode = "panel"
	signInByProvider signInMode = "provider"
)

// signInRoutes atende a entrada por senha, a troca da senha temporária e a
// recuperação da senha, pela tela do painel.
type signInRoutes struct {
	access  *core.AccountAccess
	cookies cookies
	mode    signInMode
}

func (h signInRoutes) pathPrefix() string { return authPrefix }

func (h signInRoutes) register(mux *http.ServeMux) {
	for pattern, handler := range h.handlers() {
		mux.HandleFunc(pattern, withoutCaching(handler))
	}
}

// WHY: com o login pela página do provedor, as rotas de senha nem existem; o BFF
// responde por elas como por qualquer rota desconhecida.
func (h signInRoutes) handlers() map[string]http.HandlerFunc {
	handlers := map[string]http.HandlerFunc{"GET " + signInPath: h.options}
	if h.mode == signInByProvider {
		return handlers
	}
	handlers["POST "+signInPath] = h.signIn
	handlers["POST "+newPasswordPath] = h.replaceTemporaryPassword
	handlers["POST "+passwordResetCodePath] = h.requestResetCode
	handlers["POST "+passwordResetPath] = h.resetPassword
	return handlers
}

type signInOptionsResponse struct {
	Mode         signInMode           `json:"mode"`
	PasswordRule passwordRuleResponse `json:"passwordRule"`
}

type passwordRuleResponse struct {
	MinLength int  `json:"minLength"`
	Lowercase bool `json:"lowercase"`
	Uppercase bool `json:"uppercase"`
	Number    bool `json:"number"`
	Symbol    bool `json:"symbol"`
}

func (h signInRoutes) options(w http.ResponseWriter, r *http.Request) {
	rule := h.access.Rule()
	writeJSON(w, r, http.StatusOK, signInOptionsResponse{
		Mode: h.mode,
		PasswordRule: passwordRuleResponse{
			MinLength: rule.MinLength,
			Lowercase: rule.Lowercase,
			Uppercase: rule.Uppercase,
			Number:    rule.Number,
			Symbol:    rule.Symbol,
		},
	})
}

type signInStatus string

const (
	statusSignedIn            signInStatus = "signed_in"
	statusNewPasswordRequired signInStatus = "new_password_required"
)

type signInResponse struct {
	Status   signInStatus `json:"status"`
	ReturnTo string       `json:"returnTo,omitempty"`
}

type signInBody struct {
	Account  string `json:"account"`
	Password string `json:"password"`
	ReturnTo string `json:"returnTo"`
}

func (b signInBody) valid() bool {
	return validAccount(b.Account) && validPassword(b.Password) && validReturnTo(b.ReturnTo)
}

func (h signInRoutes) signIn(w http.ResponseWriter, r *http.Request) {
	var body signInBody
	if err := readAccessBody(w, r, &body); err != nil {
		failAccess(w, r, signInEvents, err)
		return
	}
	result, err := h.access.SignIn(r.Context(), core.SignInRequest(body))
	if err == nil && result.PasswordStep != nil {
		err = h.cookies.setPasswordStep(w, *result.PasswordStep)
	}
	if err != nil {
		failAccess(w, r, signInEvents, err)
		return
	}
	if result.PasswordStep != nil {
		slog.InfoContext(r.Context(), "sign_in_new_password_required")
		writeJSON(w, r, http.StatusOK, signInResponse{Status: statusNewPasswordRequired})
		return
	}
	slog.InfoContext(r.Context(), "sign_in_completed")
	h.openSession(w, r, result.Login)
}

type newPasswordBody struct {
	Password string `json:"password"`
	ReturnTo string `json:"returnTo"`
}

func (b newPasswordBody) valid() bool {
	return validPassword(b.Password) && validReturnTo(b.ReturnTo)
}

func (h signInRoutes) replaceTemporaryPassword(w http.ResponseWriter, r *http.Request) {
	var body newPasswordBody
	if err := readAccessBody(w, r, &body); err != nil {
		failAccess(w, r, temporaryPasswordEvents, err)
		return
	}
	login, err := h.access.ReplaceTemporaryPassword(r.Context(), core.TemporaryPasswordReplacement{
		Step:     h.cookies.passwordStep(r),
		Password: body.Password,
		ReturnTo: body.ReturnTo,
	})
	if errors.Is(err, core.ErrPasswordStepExpired) {
		h.cookies.clearPasswordStep(w)
	}
	if err != nil {
		failAccess(w, r, temporaryPasswordEvents, err)
		return
	}
	slog.InfoContext(r.Context(), "temporary_password_replaced")
	h.openSession(w, r, login)
}

func (h signInRoutes) openSession(w http.ResponseWriter, r *http.Request, login core.LoginResult) {
	h.cookies.clearPasswordStep(w)
	h.cookies.setSession(w, login.Tokens)
	writeJSON(w, r, http.StatusOK, signInResponse{Status: statusSignedIn, ReturnTo: login.ReturnTo})
}

type passwordResetCodeBody struct {
	Account string `json:"account"`
}

func (b passwordResetCodeBody) valid() bool { return validAccount(b.Account) }

// WHY: a conta que não pode receber o código responde como a que pode, para a
// tela não dizer quais contas existem; o motivo vai só para o log e a medida.
func (h signInRoutes) requestResetCode(w http.ResponseWriter, r *http.Request) {
	var body passwordResetCodeBody
	err := readAccessBody(w, r, &body)
	if err == nil {
		err = h.access.RequestResetCode(r.Context(), body.Account)
	}
	reason, withheld := withheldReason(err)
	if err != nil && !withheld {
		failAccess(w, r, resetCodeEvents, err)
		return
	}
	if withheld {
		slog.WarnContext(r.Context(), resetCodeEvents.refused, "reason", reason)
		recordRefusal(r, http.StatusNoContent, reason)
	} else {
		slog.InfoContext(r.Context(), "password_reset_code_requested")
	}
	w.WriteHeader(http.StatusNoContent)
}

type passwordResetBody struct {
	Account  string `json:"account"`
	Code     string `json:"code"`
	Password string `json:"password"`
}

func (b passwordResetBody) valid() bool {
	return validAccount(b.Account) && hasLength(b.Code, 1, maxResetCodeLength) && validPassword(b.Password)
}

type passwordResetResponse struct {
	OtherSessionsEnded bool `json:"otherSessionsEnded"`
}

func (h signInRoutes) resetPassword(w http.ResponseWriter, r *http.Request) {
	var body passwordResetBody
	if err := readAccessBody(w, r, &body); err != nil {
		failAccess(w, r, passwordResetEvents, err)
		return
	}
	result, err := h.access.ResetPassword(r.Context(), core.PasswordReset(body))
	if err != nil {
		failAccess(w, r, passwordResetEvents, err)
		return
	}
	h.cookies.clearSession(w)
	h.cookies.clearPasswordStep(w)
	slog.InfoContext(r.Context(), "password_reset_completed")
	if result.EndSessionsError != nil {
		slog.ErrorContext(r.Context(), "password_reset_sessions_not_ended", "error", result.EndSessionsError)
	}
	writeJSON(w, r, http.StatusOK, passwordResetResponse{OtherSessionsEnded: result.EndSessionsError == nil})
}

// NOTE: os limites do contrato.
const (
	maxAccountLength   = 254
	maxPasswordLength  = 256
	maxResetCodeLength = 32
	maxReturnToLength  = 2048
)

type accessBody interface{ valid() bool }

// readAccessBody lê o corpo de uma rota de entrar e confere os limites dele.
func readAccessBody[T any, Body interface {
	*T
	accessBody
}](w http.ResponseWriter, r *http.Request, body Body) error {
	if err := readClosedJSON(w, r, maxAccessBodyBytes, body); err != nil {
		return err
	}
	if !body.valid() {
		return errInvalidBody
	}
	return nil
}

func validAccount(account string) bool { return hasLength(account, 1, maxAccountLength) }

func validPassword(password string) bool { return hasLength(password, 1, maxPasswordLength) }

func validReturnTo(returnTo string) bool { return hasLength(returnTo, 0, maxReturnToLength) }

func hasLength(text string, shortest, longest int) bool {
	length := utf8.RuneCountInString(text)
	return length >= shortest && length <= longest
}
