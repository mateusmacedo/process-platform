// Package soapcall é o conector da atividade soap.call: chama a operação de um
// contrato importado por SOAP 1.1 ou 1.2, no estilo document/literal, pela
// saída HTTP comum aos conectores.
package soapcall

import (
	"context"
	"fmt"
	"net/http"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

// Connector implementa core.ActivityHandler para soap.call: monta o envelope
// pelo vínculo do contrato importado e devolve só os campos que ele declara.
type Connector struct {
	client *outbound.Client
}

// New cria o conector sobre o cliente da saída.
func New(client *outbound.Client) *Connector {
	return &Connector{client: client}
}

// Execute faz a chamada da operação; a falha volta como *core.CallError.
func (c *Connector) Execute(ctx context.Context, request core.Request) (core.Result, error) {
	layout, known := layoutOf(request)
	if !known {
		return core.Result{}, outbound.InvalidOperation()
	}
	body, err := layout.envelope(request.Input)
	if err != nil {
		return core.Result{}, err
	}
	target, err := outbound.Endpoint(request.Connection.Destination)
	if err != nil {
		return core.Result{}, err
	}
	call := outbound.Call{Method: http.MethodPost, Target: target, Body: body, ContentType: layout.contentType(), Headers: layout.actionHeader()}
	response, err := c.client.Send(ctx, request, call)
	if err != nil {
		return core.Result{}, err
	}
	defer response.Body.Close()

	output, err := layout.readAnswer(response)
	if err != nil {
		return core.Result{}, err
	}
	return core.Result{Output: output, Effect: core.EffectSummary{Summary: fmt.Sprintf("HTTP %d", response.StatusCode)}}, nil
}
