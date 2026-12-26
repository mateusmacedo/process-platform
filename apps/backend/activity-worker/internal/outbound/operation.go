package outbound

import (
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"strconv"
	"strings"

	"apps/backend/activity-worker/internal/core"
)

const (
	maxResponseBytes = 1024 * 1024
	maxOutputBytes   = 64 * 1024
	maxNamedFields   = 5
)

const (
	invalidOperationMessage = "O contrato da operação não pode ser chamado com esta conexão. Revise a operação e a conexão."
	invalidValueMessage     = "O valor de um campo não cabe no lugar dele na chamada."
)

// CallsAgain avisa, no fim da mensagem de uma resposta que não se lê, que a
// operação pode já ter sido feita.
const CallsAgain = " Tentar de novo chama o serviço outra vez."

// InvalidOperation é a recusa do contrato que o conector não sabe chamar.
func InvalidOperation() error {
	return Refused(core.CodeInvalidOperation, invalidOperationMessage, nil)
}

// InvalidValue é a recusa do valor que não cabe no lugar do campo; o valor não
// aparece nela.
func InvalidValue(field string) error {
	failure := Refused(CodeInvalidInput, invalidValueMessage, nil)
	failure.Fields = []core.FieldViolation{{Name: field, Message: core.FieldInvalid}}
	return failure
}

// PlainText escreve o valor fora do JSON: o número sai sem expoente e sem
// casa decimal à toa.
func PlainText(value any) string {
	switch typed := value.(type) {
	case string:
		return typed
	case float64:
		return strconv.FormatFloat(typed, 'f', -1, 64)
	case bool:
		return strconv.FormatBool(typed)
	default:
		return ""
	}
}

// AnswerFailure classifica o estado da resposta que não conclui a operação; nil
// no 2xx.
//
// WHY: o redirecionamento não é seguido, e a operação só diz o que devolve no
// 2xx; dado por sucesso, o desvio para uma tela de login passaria calado.
func AnswerFailure(status int) error {
	if failure := StatusFailure(status); failure != nil {
		return failure
	}
	if status >= http.StatusMultipleChoices {
		return Unanswered(CodeResponseInvalid, fmt.Sprintf("O serviço respondeu com um redirecionamento (HTTP %d), que não é seguido.", status), nil)
	}
	return nil
}

// ReadResponse lê a resposta inteira, até 1 MiB.
//
// WHY: a resposta que não se lê vem depois do efeito. Por isso ela é
// CallUnanswered, e não recusa: como recusa, uma reserva já feita seguiria
// pelo caminho do erro.
func ReadResponse(body io.Reader) ([]byte, error) {
	content, err := io.ReadAll(io.LimitReader(body, maxResponseBytes+1))
	if err != nil {
		return nil, Unanswered(CodeNoResponse, "A chamada saiu e a resposta não chegou inteira."+CallsAgain, WithoutURL(err))
	}
	if len(content) > maxResponseBytes {
		return nil, Unanswered(CodeResponseTooLarge, "O serviço respondeu com sucesso, mas a resposta passa de 1 MiB."+CallsAgain, nil)
	}
	return content, nil
}

// DeclaredOutput devolve só os campos que a operação declara, conferidos contra
// ela e dentro do limite do que a etapa guarda.
func DeclaredOutput(fields []core.OperationField, values map[string]any) (map[string]any, error) {
	output := core.DeclaredOnly(fields, values)
	if violations := core.CheckFields(fields, output); len(violations) > 0 {
		return nil, outOfContract(violations)
	}
	if err := checkOutputSize(output); err != nil {
		return nil, err
	}
	return output, nil
}

func outOfContract(violations []core.FieldViolation) error {
	message := fmt.Sprintf("O serviço respondeu com sucesso, mas a resposta não segue o contrato (%s).%s", fieldNames(violations), CallsAgain)
	failure := Unanswered(CodeResponseInvalid, message, nil)
	failure.Fields = violations
	return failure
}

func fieldNames(violations []core.FieldViolation) string {
	names := make([]string, 0, maxNamedFields)
	for _, violation := range violations[:min(len(violations), maxNamedFields)] {
		names = append(names, violation.Name)
	}
	listed := "campos: " + strings.Join(names, ", ")
	if left := len(violations) - maxNamedFields; left > 0 {
		listed += fmt.Sprintf(" e mais %d", left)
	}
	return listed
}

func checkOutputSize(output map[string]any) error {
	encoded, err := json.Marshal(output)
	if err != nil {
		return Unanswered(CodeResponseInvalid, "O serviço respondeu com sucesso, mas os dados da resposta não podem ser guardados."+CallsAgain, nil)
	}
	if len(encoded) > maxOutputBytes {
		return Unanswered(CodeResponseTooLarge, "O serviço respondeu com sucesso, mas os dados da resposta passam de 64 KiB."+CallsAgain, nil)
	}
	return nil
}
