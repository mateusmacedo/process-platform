package httpcall

import (
	"encoding/json"
	"io"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

// readOutput lê a resposta e devolve só os campos que a operação declara.
func readOutput(operation *core.Operation, body io.Reader) (map[string]any, error) {
	output := make(map[string]any, len(operation.Output))
	if len(operation.Output) == 0 {
		return output, nil
	}
	content, err := outbound.ReadResponse(body)
	if err != nil {
		return nil, err
	}
	if err := fillOutput(output, operation.HTTP.Output, content); err != nil {
		return nil, err
	}
	return outbound.DeclaredOutput(operation.Output, output)
}

// fillOutput põe em output o valor de cada campo do contrato que a resposta
// traz. O corpo vazio não traz nenhum.
func fillOutput(output map[string]any, places []core.HTTPOutput, content []byte) error {
	if len(content) == 0 {
		return nil
	}
	var root any
	if err := json.Unmarshal(content, &root); err != nil {
		return outbound.Unanswered(outbound.CodeResponseInvalid, "O serviço respondeu com sucesso, mas a resposta não é JSON."+outbound.CallsAgain, nil)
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
