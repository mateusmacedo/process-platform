package httpcall

import (
	"errors"
	"fmt"
	"net/http"
	"net/url"

	"apps/backend/activity-worker/internal/core"
)

const (
	codeInvalidInput       = "invalid_input"
	codeInvalidDestination = "invalid_destination"
	codeInvalidConnection  = "invalid_connection"
	codeDestinationBlocked = "destination_blocked"
	codeUnreachable        = "destination_unreachable"
	codeNoResponse         = "no_response"
	codeClientError        = "http_client_error"
	codeThrottled          = "http_throttled"
	codeServerError        = "http_server_error"
	codeSecretMissing      = "secret_missing"
	codeSecretUnavailable  = "secret_unavailable"
	codeOperationError     = "operation_error"
	codeResponseInvalid    = "response_invalid"
	codeResponseTooLarge   = "response_too_large"
)

const invalidDestinationMessage = "O destino da conexão não é um endereço HTTP válido."

// WHY: a mesma mensagem e o mesmo código servem ao endereço interno e ao nome
// que não resolve; se diferissem, quem administra conexões descobriria quais
// nomes a zona privada de DNS do worker resolve.
const unusableDestinationMessage = "O destino da conexão não pode ser usado: ele não resolve para um endereço público."

func refused(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallRefused, Code: code, Message: message, Cause: cause}
}

func notSent(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallNotSent, Code: code, Message: message, Cause: cause}
}

func unanswered(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallUnanswered, Code: code, Message: message, Cause: cause}
}

// transportFailure classifica a falha sem resposta HTTP pelo ponto em que ela
// aconteceu: o destino bloqueado e o nome que não resolve são recusa
// definitiva; antes de obter a conexão (falha temporária de DNS, conexão
// recusada, TLS, prazo na discagem), a chamada não saiu; depois, pode ter saído.
func transportFailure(err error, mayHaveSent bool) *core.CallError {
	err = withoutURL(err)
	if failure := blockedFailure(err); failure != nil {
		return failure
	}
	if !mayHaveSent {
		return notSent(codeUnreachable, "Não foi possível conectar ao destino da conexão.", err)
	}
	return unanswered(codeNoResponse, "A chamada saiu e o destino não respondeu.", err)
}

// withoutURL tira o endereço do erro do cliente HTTP, que vai para o log.
//
// WHY: o url.Error cita o endereço inteiro, com a query, que pode levar token;
// a operação e a causa bastam para investigar.
func withoutURL(err error) error {
	var urlErr *url.Error
	if errors.As(err, &urlErr) {
		return fmt.Errorf("%s: %w", urlErr.Op, urlErr.Err)
	}
	return err
}

// statusFailure classifica a resposta que não é sucesso: 4xx é recusa
// definitiva, salvo o 429, que pede para esperar e não teve efeito; 5xx não
// confirma se o efeito aconteceu. As demais respostas (2xx e 3xx, sem seguir o
// redirecionamento) concluem a chamada.
func statusFailure(status int) *core.CallError {
	switch {
	case status == http.StatusTooManyRequests:
		return notSent(codeThrottled, "O destino pediu para esperar antes de nova chamada (HTTP 429).", nil)
	case status >= 400 && status < 500:
		return refused(codeClientError, fmt.Sprintf("O destino recusou a chamada com HTTP %d.", status), nil)
	case status >= 500:
		return unanswered(codeServerError, fmt.Sprintf("O destino respondeu HTTP %d, sem confirmar o efeito.", status), nil)
	default:
		return nil
	}
}
