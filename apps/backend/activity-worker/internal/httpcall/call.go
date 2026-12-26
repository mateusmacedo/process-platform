package httpcall

import (
	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

var allowedMethods = map[string]bool{"GET": true, "POST": true, "PUT": true, "PATCH": true, "DELETE": true}

// parseCall confere a entrada e a conexão de novo, mesmo depois do esquema:
// o conector não confia que cada chamador validou, e o destino é o ponto
// sensível (SSRF).
func parseCall(request core.Request) (outbound.Call, error) {
	method, _ := request.Input["method"].(string)
	path, _ := request.Input["path"].(string)
	body, _ := request.Input["body"].(string)
	contentType, _ := request.Input["contentType"].(string)
	if !allowedMethods[method] {
		return outbound.Call{}, outbound.Refused(outbound.CodeInvalidInput, "O método da requisição HTTP não é aceito.", nil)
	}
	if !outbound.ValidHeaders(request.Connection) {
		return outbound.Call{}, outbound.Refused(outbound.CodeInvalidConnection, "A conexão tem um nome de cabeçalho inválido.", nil)
	}
	target, err := outbound.Target(request.Connection.Destination, path)
	if err != nil {
		return outbound.Call{}, err
	}
	return outbound.Call{Method: method, Target: target, Body: body, ContentType: contentType}, nil
}
