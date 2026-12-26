package httpcall

import (
	"context"
	"fmt"
	"net/http"

	"apps/backend/activity-worker/internal/core"
)

// OperationConnector implementa core.ActivityHandler para http.operation: monta
// o pedido pelo vínculo do contrato importado e devolve só os campos que ele
// declara. O destino, o segredo e a proteção contra a rede interna são os do
// Connector.
type OperationConnector struct {
	connector *Connector
}

// NewOperation cria o conector da operação sobre o cliente de http.request.
func NewOperation(connector *Connector) *OperationConnector {
	return &OperationConnector{connector: connector}
}

// Execute faz a chamada da operação; a falha volta como *core.CallError.
func (c *OperationConnector) Execute(ctx context.Context, request core.Request) (core.Result, error) {
	parsed, err := operationCall(request)
	if err != nil {
		return core.Result{}, err
	}
	httpRequest, err := c.connector.newRequest(ctx, request, parsed)
	if err != nil {
		return core.Result{}, err
	}
	response, err := c.connector.exchange(httpRequest)
	if err != nil {
		return core.Result{}, err
	}
	defer response.Body.Close()

	if failure := operationFailure(request.Operation.HTTP.Faults, response.StatusCode); failure != nil {
		return core.Result{}, failure
	}
	output, err := readOutput(request.Operation, response.Body)
	if err != nil {
		return core.Result{}, err
	}
	return core.Result{Output: output, Effect: core.EffectSummary{Summary: fmt.Sprintf("HTTP %d", response.StatusCode)}}, nil
}

// operationFailure classifica a resposta que não conclui a operação: a recusa
// que o contrato declara leva o código do erro dela, e as demais são as de
// http.request.
//
// WHY: o redirecionamento não é seguido, e a operação só diz o que devolve no
// 2xx; dado por sucesso, o desvio para uma tela de login passaria calado.
func operationFailure(faults []core.HTTPFault, status int) error {
	if code := declaredFault(faults, status); code != "" {
		failure := refused(codeOperationError, fmt.Sprintf("O serviço recusou a operação com HTTP %d.", status), nil)
		failure.DeclaredCode = code
		return failure
	}
	if failure := statusFailure(status); failure != nil {
		return failure
	}
	if status >= http.StatusMultipleChoices {
		return unanswered(codeResponseInvalid, fmt.Sprintf("O serviço respondeu com um redirecionamento (HTTP %d), que não é seguido.", status), nil)
	}
	return nil
}

// declaredFault devolve o código do erro que o contrato liga ao estado.
//
// WHY: só o 4xx definitivo é resposta do negócio. O 408, o 429 e o 5xx dizem
// respeito ao momento, e no 5xx o efeito pode ter acontecido: como erro da
// operação, seguiriam pela borda e o esconderiam.
func declaredFault(faults []core.HTTPFault, status int) string {
	if status < 400 || status > 499 || status == http.StatusRequestTimeout || status == http.StatusTooManyRequests {
		return ""
	}
	for _, fault := range faults {
		if fault.Status == status {
			return fault.Code
		}
	}
	return ""
}
