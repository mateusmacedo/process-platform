package main

import (
	"context"
	"errors"
	"time"

	"apps/backend/activity-worker/internal/core"
)

// Nomes das métricas da chamada ao conector.
const (
	metricCallDuration = "ConnectorCallDuration"
	metricCallFailures = "ConnectorFailures"
	connectorDimension = "Connector"
)

// Conectores, como a dimensão Connector os diz.
//
// NOTE: o SOAP sai pela conexão HTTP e tem nome próprio, para a falha de um
// serviço não se misturar com a do outro.
const (
	connectorHTTP  = "http"
	connectorSOAP  = "soap"
	connectorEmail = "email"
)

// callOutcomeNames dá nome, na linha EMF, ao que se sabe do efeito na falha;
// o erro que não é *core.CallError vale como sem resposta, como no núcleo.
var callOutcomeNames = map[core.CallOutcome]string{
	core.CallNotSent:    "not_sent",
	core.CallRefused:    "refused",
	core.CallUnanswered: "unanswered",
}

// measuredConnector mede cada chamada ao conector: a duração e se falhou, com
// a dimensão do conector.
//
// WHY: o ConnectorFailures sai com 0 no sucesso e 1 na falha; assim o
// SampleCount é o número de chamadas e o Average é a taxa de falha, sem uma
// terceira métrica. Os ids e o desfecho ficam como propriedades, e não como
// dimensões, para não multiplicar as séries.
type measuredConnector struct {
	connector string
	next      core.ActivityHandler
	metrics   *metricsWriter
}

func measured(connector string, next core.ActivityHandler, metrics *metricsWriter) core.ActivityHandler {
	return measuredConnector{connector: connector, next: next, metrics: metrics}
}

func (m measuredConnector) Execute(ctx context.Context, request core.Request) (core.Result, error) {
	started := time.Now()
	result, err := m.next.Execute(ctx, request)
	m.report(request, time.Since(started), err)
	return result, err
}

func (m measuredConnector) report(request core.Request, elapsed time.Duration, err error) {
	failures := int64(0)
	properties := map[string]string{
		"activity":     request.Activity.TaskName(),
		"workspaceId":  request.WorkspaceID,
		"runId":        request.RunID,
		"activationId": request.ActivationID,
	}
	if err != nil {
		failures = 1
		properties["outcome"] = outcomeOf(err)
	}
	m.metrics.emit([]dimension{{name: connectorDimension, value: m.connector}}, []metric{
		{name: metricCallDuration, unit: unitMilliseconds, value: elapsed.Milliseconds()},
		{name: metricCallFailures, unit: unitCount, value: failures},
	}, properties)
}

func outcomeOf(err error) string {
	var call *core.CallError
	if errors.As(err, &call) {
		if name, known := callOutcomeNames[call.Outcome]; known {
			return name
		}
	}
	return callOutcomeNames[core.CallUnanswered]
}
