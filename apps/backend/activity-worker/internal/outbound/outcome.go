package outbound

import (
	"errors"
	"fmt"
	"net/http"
	"net/url"

	"apps/backend/activity-worker/internal/core"
)

// Códigos estáveis da falha da chamada, iguais nos conectores que saem por HTTP.
const (
	CodeInvalidInput       = "invalid_input"
	CodeInvalidDestination = "invalid_destination"
	CodeInvalidConnection  = "invalid_connection"
	CodeDestinationBlocked = "destination_blocked"
	CodeUnreachable        = "destination_unreachable"
	CodeNoResponse         = "no_response"
	CodeClientError        = "http_client_error"
	CodeThrottled          = "http_throttled"
	CodeServerError        = "http_server_error"
	CodeSecretMissing      = "secret_missing"
	CodeSecretUnavailable  = "secret_unavailable"
	CodeOperationError     = "operation_error"
	CodeResponseInvalid    = "response_invalid"
	CodeResponseTooLarge   = "response_too_large"
)

const invalidDestinationMessage = "O destino da conexão não é um endereço HTTP válido."

// WHY: a mesma mensagem e o mesmo código servem ao endereço interno e ao nome
// que não resolve; se diferissem, quem administra conexões descobriria quais
// nomes a zona privada de DNS do worker resolve.
const unusableDestinationMessage = "O destino da conexão não pode ser usado: ele não resolve para um endereço público."

// Refused é a falha definitiva: o destino recusou, ou a chamada não pode ser
// feita, e repetir não resolve.
func Refused(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallRefused, Code: code, Message: message, Cause: cause}
}

// NotSent é a falha da chamada que não saiu ou que o destino adiou; repetir é
// seguro.
func NotSent(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallNotSent, Code: code, Message: message, Cause: cause}
}

// Unanswered é a falha da chamada que saiu e não confirmou o efeito.
func Unanswered(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallUnanswered, Code: code, Message: message, Cause: cause}
}

// transportFailure classifica a falha sem resposta HTTP pelo ponto em que ela
// aconteceu: o destino bloqueado e o nome que não resolve são recusa
// definitiva; antes de obter a conexão (falha temporária de DNS, conexão
// recusada, TLS, prazo na discagem), a chamada não saiu; depois, pode ter saído.
func transportFailure(err error, mayHaveSent bool) *core.CallError {
	err = WithoutURL(err)
	if failure := blockedFailure(err); failure != nil {
		return failure
	}
	if !mayHaveSent {
		return NotSent(CodeUnreachable, "Não foi possível conectar ao destino da conexão.", err)
	}
	return Unanswered(CodeNoResponse, "A chamada saiu e o destino não respondeu.", err)
}

// WithoutURL tira o endereço do erro do cliente HTTP, que vai para o log.
//
// WHY: o url.Error cita o endereço inteiro, com a query, que pode levar token;
// a operação e a causa bastam para investigar.
func WithoutURL(err error) error {
	var urlErr *url.Error
	if errors.As(err, &urlErr) {
		return fmt.Errorf("%s: %w", urlErr.Op, urlErr.Err)
	}
	return err
}

// StatusFailure classifica a resposta que não é sucesso: 4xx é recusa
// definitiva, salvo o 429, que pede para esperar e não teve efeito; 5xx não
// confirma se o efeito aconteceu. As demais respostas (2xx e 3xx, sem seguir o
// redirecionamento) concluem a chamada.
func StatusFailure(status int) *core.CallError {
	switch {
	case status == http.StatusTooManyRequests:
		return NotSent(CodeThrottled, "O destino pediu para esperar antes de nova chamada (HTTP 429).", nil)
	case status >= 400 && status < 500:
		return Refused(CodeClientError, fmt.Sprintf("O destino recusou a chamada com HTTP %d.", status), nil)
	case status >= 500:
		return Unanswered(CodeServerError, fmt.Sprintf("O destino respondeu HTTP %d, sem confirmar o efeito.", status), nil)
	default:
		return nil
	}
}
