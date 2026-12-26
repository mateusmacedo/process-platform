package httpcall

import (
	"encoding/json"
	"fmt"
	"io"
	"strings"

	"apps/backend/activity-worker/internal/core"
)

const (
	maxResponseBytes = 1024 * 1024
	maxOutputBytes   = 64 * 1024
	maxNamedFields   = 5
)

const callsAgain = " Tentar de novo chama o serviço outra vez."

// readOutput lê a resposta e devolve só os campos que a operação declara.
//
// WHY: a resposta fora do contrato vem depois do efeito. Por isso ela é
// CallUnanswered, e não recusa: como recusa, uma reserva já feita seguiria
// pelo caminho do erro.
func readOutput(operation *core.Operation, body io.Reader) (map[string]any, error) {
	output := make(map[string]any, len(operation.Output))
	if len(operation.Output) == 0 {
		return output, nil
	}
	content, err := io.ReadAll(io.LimitReader(body, maxResponseBytes+1))
	if err != nil {
		return nil, unanswered(codeNoResponse, "A chamada saiu e a resposta não chegou inteira."+callsAgain, withoutURL(err))
	}
	if len(content) > maxResponseBytes {
		return nil, unanswered(codeResponseTooLarge, "O serviço respondeu com sucesso, mas a resposta passa de 1 MiB."+callsAgain, nil)
	}
	if err := fillOutput(output, operation.HTTP.Output, content); err != nil {
		return nil, err
	}
	output = core.DeclaredOnly(operation.Output, output)
	if violations := core.CheckFields(operation.Output, output); len(violations) > 0 {
		return nil, outOfContract(violations)
	}
	if err := checkOutputSize(output); err != nil {
		return nil, err
	}
	return output, nil
}

// fillOutput põe em output o valor de cada campo do contrato que a resposta
// traz. O corpo vazio não traz nenhum.
func fillOutput(output map[string]any, places []core.HTTPOutput, content []byte) error {
	if len(content) == 0 {
		return nil
	}
	var root any
	if err := json.Unmarshal(content, &root); err != nil {
		return unanswered(codeResponseInvalid, "O serviço respondeu com sucesso, mas a resposta não é JSON."+callsAgain, nil)
	}
	members, _ := root.(map[string]any)
	for _, place := range places {
		value := members[place.Name]
		if place.Name == "" {
			value = root
		}
		if value != nil {
			output[place.Field] = value
		}
	}
	return nil
}

func outOfContract(violations []core.FieldViolation) error {
	message := fmt.Sprintf("O serviço respondeu com sucesso, mas a resposta não segue o contrato (%s).%s", fieldNames(violations), callsAgain)
	failure := unanswered(codeResponseInvalid, message, nil)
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
		return unanswered(codeResponseInvalid, "O serviço respondeu com sucesso, mas os dados da resposta não podem ser guardados."+callsAgain, nil)
	}
	if len(encoded) > maxOutputBytes {
		return unanswered(codeResponseTooLarge, "O serviço respondeu com sucesso, mas os dados da resposta passam de 64 KiB."+callsAgain, nil)
	}
	return nil
}
