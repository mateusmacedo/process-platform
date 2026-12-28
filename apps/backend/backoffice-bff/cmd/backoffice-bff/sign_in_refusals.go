package main

import (
	"errors"
	"log/slog"
	"net/http"
	"strconv"
	"strings"

	"apps/backend/backoffice-bff/internal/core"
)

// accessEvents são as linhas de log de uma operação de acesso que não deu certo:
// a recusa prevista e a falha do provedor.
type accessEvents struct {
	refused string
	failed  string
}

var (
	signInEvents            = accessEvents{refused: "sign_in_refused", failed: "sign_in_failed"}
	temporaryPasswordEvents = accessEvents{refused: "temporary_password_refused", failed: "temporary_password_failed"}
	resetCodeEvents         = accessEvents{refused: "password_reset_code_refused", failed: "password_reset_code_failed"}
	passwordResetEvents     = accessEvents{refused: "password_reset_refused", failed: "password_reset_failed"}
)

// accessRefusal é a resposta a uma recusa prevista. Os códigos são a lista
// fechada `AuthErrorCode` do contrato.
type accessRefusal struct {
	cause   error
	status  int
	code    string
	message string
}

const (
	codePasswordRuleNotMet  = "password_rule_not_met"
	codeIdentityUnavailable = "identity_unavailable"
)

var accessRefusals = []accessRefusal{
	{errBodyTooLarge, http.StatusRequestEntityTooLarge, "payload_too_large", "O pedido é grande demais"},
	{errInvalidBody, http.StatusBadRequest, "invalid_input", "Confira os campos e tente de novo"},
	{core.ErrInvalidAccessInput, http.StatusBadRequest, "invalid_input", "Confira os campos e tente de novo"},
	{core.ErrInvalidCredentials, http.StatusUnauthorized, "invalid_credentials", "Usuário ou senha incorretos"},
	{core.ErrAccountInactive, http.StatusForbidden, "account_inactive", "Esta conta está desativada. Fale com quem administra o painel"},
	{core.ErrTemporaryPasswordExpired, http.StatusForbidden, "temporary_password_expired", "A senha temporária venceu. Peça um convite novo a quem administra o painel"},
	{core.ErrPasswordResetRequired, http.StatusForbidden, "password_reset_required", "Esta conta precisa de uma senha nova. Use a opção de recuperar a senha"},
	{core.ErrPasswordStepExpired, http.StatusUnauthorized, "password_step_expired", "O tempo para definir a senha acabou. Entre de novo"},
	{core.ErrInvalidResetCode, http.StatusUnprocessableEntity, "invalid_reset_code", "Código incorreto"},
	{core.ErrResetCodeExpired, http.StatusUnprocessableEntity, "reset_code_expired", "O código venceu. Peça outro"},
	{core.ErrTooManyAttempts, http.StatusTooManyRequests, "too_many_attempts", "Tentativas demais. Espere um pouco e tente de novo"},
}

func accessRefusalOf(err error) (accessRefusal, bool) {
	var rule *core.PasswordRuleError
	if errors.As(err, &rule) {
		return accessRefusal{err, http.StatusUnprocessableEntity, codePasswordRuleNotMet, passwordRuleMessage(rule)}, true
	}
	for _, refusal := range accessRefusals {
		if errors.Is(err, refusal.cause) {
			return refusal, true
		}
	}
	return accessRefusal{}, false
}

// failAccess responde à operação de acesso que não deu certo e a registra: a
// recusa prevista com o motivo, e o resto como falha do provedor.
func failAccess(w http.ResponseWriter, r *http.Request, events accessEvents, err error) {
	refusal, expected := accessRefusalOf(err)
	if !expected {
		slog.ErrorContext(r.Context(), events.failed, "error", err)
		writeError(w, r, http.StatusBadGateway, codeIdentityUnavailable, "Não foi possível falar com o provedor de identidade agora")
		return
	}
	slog.WarnContext(r.Context(), events.refused, "reason", refusal.code)
	writeError(w, r, refusal.status, refusal.code, refusal.message)
}

// NOTE: os motivos que a pessoa não recebe ao pedir o código.
var withheldReasons = map[error]string{
	core.ErrUnknownAccount:           "unknown_account",
	core.ErrAccountInactive:          "account_inactive",
	core.ErrTemporaryPasswordPending: "temporary_password_pending",
	core.ErrResetCodeNotDeliverable:  "code_not_deliverable",
}

func withheldReason(err error) (string, bool) {
	for cause, reason := range withheldReasons {
		if errors.Is(err, cause) {
			return reason, true
		}
	}
	return "", false
}

func passwordRuleMessage(rule *core.PasswordRuleError) string {
	if len(rule.Unmet) == 0 {
		return "O provedor de identidade recusou esta senha. Escolha outra"
	}
	missing := make([]string, 0, len(rule.Unmet))
	for _, requirement := range rule.Unmet {
		missing = append(missing, requirementText(requirement, rule.MinLength))
	}
	return "A senha nova precisa " + strings.Join(missing, ", ")
}

func requirementText(requirement core.PasswordRequirement, minLength int) string {
	switch requirement {
	case core.RequiresMinLength:
		return "ter pelo menos " + strconv.Itoa(minLength) + " caracteres"
	case core.RequiresLowercase:
		return "ter uma letra minúscula"
	case core.RequiresUppercase:
		return "ter uma letra maiúscula"
	case core.RequiresNumber:
		return "ter um número"
	case core.RequiresSymbol:
		return "ter um símbolo"
	case core.RequiresNoEdgeSpace:
		return "não começar nem terminar com espaço"
	default:
		return "atender à regra do provedor"
	}
}
