// Package httpcall tem os conectores que chamam o destino da conexão HTTP do
// espaço com um pedido HTTP comum: http.request, com o método, o caminho e o
// corpo da etapa, e http.operation, com a operação de um contrato importado.
package httpcall

import (
	"context"
	"fmt"
	"io"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

const maxBodyBytes = 64 * 1024

// Connector implementa core.ActivityHandler para http.request. O prazo da
// chamada vem do ctx, que o núcleo limita ao prazo da atividade.
type Connector struct {
	client *outbound.Client
}

// New cria o conector sobre o cliente da saída.
func New(client *outbound.Client) *Connector {
	return &Connector{client: client}
}

// Execute faz a chamada e devolve status e corpo; a falha volta como
// *core.CallError.
func (c *Connector) Execute(ctx context.Context, request core.Request) (core.Result, error) {
	call, err := parseCall(request)
	if err != nil {
		return core.Result{}, err
	}
	response, err := c.client.Send(ctx, request, call)
	if err != nil {
		return core.Result{}, err
	}
	defer response.Body.Close()

	body := readBody(response.Body)
	if failure := outbound.StatusFailure(response.StatusCode); failure != nil {
		return core.Result{}, failure
	}
	output := map[string]any{"status": response.StatusCode}
	if body != "" {
		output["body"] = body
	}
	return core.Result{Output: output, Effect: core.EffectSummary{Summary: fmt.Sprintf("HTTP %d", response.StatusCode)}}, nil
}

// readBody lê até 64 KiB do corpo.
//
// WHY: o status já chegou quando a leitura do corpo falha, então o efeito é
// conhecido; o que foi lido vale como corpo, em vez de virar efeito incerto.
func readBody(body io.Reader) string {
	content, _ := io.ReadAll(io.LimitReader(body, maxBodyBytes))
	return string(content)
}
