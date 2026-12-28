package cognito

import (
	"context"
	"errors"
	"fmt"
	"net/url"
	"slices"
	"strings"

	"github.com/aws/smithy-go"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: os códigos de erro da API que o painel distingue.
const (
	codeNotAuthorized         = "NotAuthorizedException"
	codeUserNotFound          = "UserNotFoundException"
	codeUserNotConfirmed      = "UserNotConfirmedException"
	codePasswordResetRequired = "PasswordResetRequiredException"
	codeInvalidPassword       = "InvalidPasswordException"
	codePasswordReused        = "PasswordHistoryPolicyViolationException"
	codeInvalidParameter      = "InvalidParameterException"
	codeCodeMismatch          = "CodeMismatchException"
	codeExpiredCode           = "ExpiredCodeException"
	codeLimitExceeded         = "LimitExceededException"
	codeTooManyRequests       = "TooManyRequestsException"
	codeTooManyFailedAttempts = "TooManyFailedAttemptsException"
)

// WHY: o NotAuthorizedException cobre situações diferentes, e só a mensagem as
// separa. A do segredo do client é erro de configuração, e não de quem digitou.
const (
	messageDisabled          = "user is disabled"
	messageTemporaryExpired  = "temporary password has expired"
	messageAttemptsExceeded  = "password attempts exceeded"
	messageCurrentState      = "current state"
	messageWrongClientSecret = "secret hash"
	messageClientSecret      = "secret"
)

func signInError(err error) error {
	switch failure := failureOf(err); {
	case failure.exceeded():
		return core.ErrTooManyAttempts
	case failure.notAuthorized(messageDisabled), failure.code == codeUserNotConfirmed:
		return core.ErrAccountInactive
	case failure.notAuthorized(messageTemporaryExpired):
		return core.ErrTemporaryPasswordExpired
	case failure.code == codePasswordResetRequired:
		return core.ErrPasswordResetRequired
	case failure.refused(), failure.code == codeUserNotFound:
		return core.ErrInvalidCredentials
	default:
		return unexpected("AdminInitiateAuth", err)
	}
}

func passwordStepError(err error) error {
	switch failure := failureOf(err); {
	case failure.exceeded():
		return core.ErrTooManyAttempts
	case failure.passwordOutOfRule():
		return &core.PasswordRuleError{}
	case failure.notAuthorized(messageDisabled):
		return core.ErrAccountInactive
	case failure.refused(), failure.isOneOf(codeUserNotFound, codeCodeMismatch, codeExpiredCode):
		return core.ErrPasswordStepExpired
	default:
		return unexpected("AdminRespondToAuthChallenge", err)
	}
}

// WHY: o e-mail do código sai por um serviço que pode falhar depois de o
// provedor aceitar o pedido; essa falha segue como falha, e não como recusa.
func resetCodeError(err error) error {
	if err == nil {
		return nil
	}
	switch failure := failureOf(err); {
	case failure.exceeded():
		return core.ErrTooManyAttempts
	case failure.code == codeUserNotFound:
		return core.ErrUnknownAccount
	case failure.notAuthorized(messageDisabled):
		return core.ErrAccountInactive
	case failure.notAuthorized(messageCurrentState):
		return core.ErrTemporaryPasswordPending
	case failure.isOneOf(codeInvalidParameter, codeUserNotConfirmed):
		return core.ErrResetCodeNotDeliverable
	default:
		return unexpected("ForgotPassword", err)
	}
}

// WHY: a conta inexistente, a desativada e a sem e-mail confirmado respondem como
// código errado, para a tela não dizer quais contas existem.
func passwordResetError(err error) error {
	if err == nil {
		return nil
	}
	switch failure := failureOf(err); {
	case failure.exceeded():
		return core.ErrTooManyAttempts
	case failure.passwordOutOfRule():
		return &core.PasswordRuleError{}
	case failure.code == codeExpiredCode:
		return core.ErrResetCodeExpired
	case failure.refused(), failure.isOneOf(codeCodeMismatch, codeUserNotFound, codeUserNotConfirmed, codeInvalidParameter):
		return core.ErrInvalidResetCode
	default:
		return unexpected("ConfirmForgotPassword", err)
	}
}

// WHY: a pessoa apagada volta como UserNotFoundException, e não como recusa. A
// sessão acaba nos dois casos, e o resto a mantém, para tentar de novo.
func renewalError(err error) error {
	failure := failureOf(err)
	if failure.tokenRefused() || failure.code == codeUserNotFound {
		return fmt.Errorf("%w: %w", core.ErrUnauthenticated, unexpected("GetTokensFromRefreshToken", err))
	}
	return unexpected("GetTokensFromRefreshToken", err)
}

func revocationError(err error) error {
	if err == nil {
		return nil
	}
	return unexpected("RevokeToken", err)
}

func endSessionsError(err error) error {
	if err == nil {
		return nil
	}
	return unexpected("AdminUserGlobalSignOut", err)
}

// apiFailure é o código e a mensagem com que a API recusou a chamada; vazio
// quando ela não chegou a responder.
type apiFailure struct {
	code    string
	message string
}

func failureOf(err error) apiFailure {
	var response smithy.APIError
	if !errors.As(err, &response) {
		return apiFailure{}
	}
	return apiFailure{code: response.ErrorCode(), message: strings.ToLower(response.ErrorMessage())}
}

func (f apiFailure) isOneOf(codes ...string) bool {
	return slices.Contains(codes, f.code)
}

func (f apiFailure) notAuthorized(message string) bool {
	return f.code == codeNotAuthorized && strings.Contains(f.message, message)
}

func (f apiFailure) refused() bool {
	return f.code == codeNotAuthorized && !strings.Contains(f.message, messageWrongClientSecret)
}

// WHY: a renovação manda o segredo do client, e não a prova dele, e a API não
// documenta o texto da recusa de um segredo errado; qualquer menção a segredo é
// configuração, e não sessão vencida.
func (f apiFailure) tokenRefused() bool {
	return f.code == codeNotAuthorized && !strings.Contains(f.message, messageClientSecret)
}

func (f apiFailure) exceeded() bool {
	return f.isOneOf(codeLimitExceeded, codeTooManyRequests, codeTooManyFailedAttempts) ||
		f.notAuthorized(messageAttemptsExceeded)
}

func (f apiFailure) passwordOutOfRule() bool {
	return f.isOneOf(codeInvalidPassword, codePasswordReused)
}

// unexpected descreve a falha sem embrulhar o erro do SDK.
//
// WHY: a mensagem da API repete valores do pedido (a conta, e em alguns casos o
// campo recusado), e ela iria para o log.
func unexpected(operation string, err error) error {
	if failure := failureOf(err); failure.code != "" {
		return fmt.Errorf("%s recusada pelo provedor: %s", operation, failure.code)
	}
	if errors.Is(err, context.DeadlineExceeded) {
		return fmt.Errorf("%s sem resposta do provedor: %w", operation, context.DeadlineExceeded)
	}
	if errors.Is(err, context.Canceled) {
		return fmt.Errorf("%s interrompida: %w", operation, context.Canceled)
	}
	var connection *url.Error
	if errors.As(err, &connection) {
		return fmt.Errorf("%s não chegou ao provedor: %w", operation, connection.Err)
	}
	return fmt.Errorf("%s falhou sem um código da API", operation)
}
