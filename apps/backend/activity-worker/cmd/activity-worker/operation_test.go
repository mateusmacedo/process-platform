package main

import (
	"bytes"
	"context"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"testing"
	"testing/fstest"

	"go.temporal.io/sdk/testsuite"

	"apps/backend/activity-worker/internal/catalog"
	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/httpcall"
	"apps/backend/activity-worker/internal/outbound"
	"apps/backend/activity-worker/internal/soapcall"
)

const operationEntry = `{
  "name": "http.operation", "version": 1, "title": "Chamar operação HTTP",
  "category": "request", "connectionType": "http", "profile": "standard",
  "contract": "operation", "safeToRepeat": false, "timeoutSeconds": 30, "heartbeatSeconds": 10,
  "input": { "type": "object", "additionalProperties": false, "properties": {} }
}`

const soapEntry = `{
  "name": "soap.call", "version": 1, "title": "Chamar operação SOAP",
  "category": "request", "connectionType": "http", "profile": "standard",
  "contract": "operation", "safeToRepeat": false, "timeoutSeconds": 30, "heartbeatSeconds": 10,
  "input": { "type": "object", "additionalProperties": false, "properties": {} }
}`

const (
	operationMarker     = "marca-que-nao-pode-sair"
	operationCredential = "Bearer credencial-que-nao-pode-sair"
	declaredError       = "produto_reservado_por_outro"
)

type oneCredential struct{}

func (oneCredential) ConnectionSecret(context.Context, string, string) (string, bool, error) {
	return operationCredential, true, nil
}

// operationOutcome é o que a etapa e quem opera veem de uma chamada da operação.
type operationOutcome struct {
	result  core.Result
	err     error
	log     string
	metrics string
	// authorization é o cabeçalho que o serviço chamado recebeu.
	authorization string
}

func runOperation(t *testing.T, status int, body string) operationOutcome {
	t.Helper()
	return runAgainst(t, reservationRequest, status, body)
}

// runAgainst executa o pedido contra um serviço que responde sempre o mesmo.
func runAgainst(t *testing.T, requestTo func(destination string) core.Request, status int, body string) operationOutcome {
	t.Helper()
	var authorization string
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		authorization = r.Header.Get("Authorization")
		w.WriteHeader(status)
		_, _ = io.WriteString(w, body)
	}))
	t.Cleanup(server.Close)
	var logs, metrics bytes.Buffer
	registered := operationActivities(t, server, newLogger(&logs, slog.LevelInfo), newMetricsWriter(&metrics, metricsService))
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestActivityEnvironment()
	registered.register(env)

	request := requestTo(server.URL)
	value, err := env.ExecuteActivity(request.Activity.TaskName(), request)

	outcome := operationOutcome{err: err, log: logs.String(), metrics: metrics.String(), authorization: authorization}
	if err == nil {
		if err := value.Get(&outcome.result); err != nil {
			t.Fatalf("resultado: %v", err)
		}
	}
	return outcome
}

func operationActivities(t *testing.T, server *httptest.Server, logger *slog.Logger, metrics *metricsWriter) *activities {
	t.Helper()
	activityCatalog, err := catalog.Parse(fstest.MapFS{
		"http.operation.v1.json": &fstest.MapFile{Data: []byte(operationEntry)},
		"soap.call.v1.json":      &fstest.MapFile{Data: []byte(soapEntry)},
	})
	if err != nil {
		t.Fatalf("catalog.Parse: %v", err)
	}
	client := outbound.New(oneCredential{}, outbound.Options{PrivateAllowlist: []string{server.Listener.Addr().String()}})
	runner, err := core.NewRunner(core.RunnerDeps{
		Catalog: activityCatalog,
		Handlers: map[core.ActivityRef]core.ActivityHandler{
			httpOperationV1: measured(connectorHTTP, httpcall.NewOperation(client), metrics),
			soapCallV1:      measured(connectorSOAP, soapcall.New(client), metrics),
		},
		Effects:     &memEffects{effects: map[string]core.Effect{}},
		Slots:       memSlots{},
		Rates:       memRates{},
		Monitor:     engineMonitor{logger: logger},
		Clock:       systemClock{},
		NewHolderID: func() string { return "h1" },
	})
	if err != nil {
		t.Fatalf("NewRunner: %v", err)
	}
	return &activities{runner: runner, refs: []core.ActivityRef{httpOperationV1, soapCallV1}, logger: logger}
}

func reservationRequest(destination string) core.Request {
	request := activityRequest(httpOperationV1)
	request.Connection.Destination = destination
	request.Input = map[string]any{"codigo": operationMarker}
	request.Operation = &core.Operation{
		Ref:    "op-7f3a",
		Input:  []core.OperationField{{Name: "codigo", Type: core.FieldText, Required: true}},
		Output: []core.OperationField{{Name: "reserva", Type: core.FieldText, Required: true}},
		HTTP: &core.HTTPBinding{
			Method: "POST",
			Path:   "/produtos/{codigo}",
			Input:  []core.HTTPInput{{Field: "codigo", In: "path", Name: "codigo"}},
			Output: []core.HTTPOutput{{Field: "reserva", Name: "reservationId"}},
			Faults: []core.HTTPFault{{Status: 409, Code: declaredError}},
		},
	}
	return request
}

func requireInLog(t *testing.T, log string, parts ...string) {
	t.Helper()
	for _, part := range parts {
		if !strings.Contains(log, part) {
			t.Fatalf("o log não traz %s: %s", part, log)
		}
	}
}

func TestOperacaoConcluidaMostraAOperacaoNoLogENaoOsValores(t *testing.T) {
	outcome := runOperation(t, 201, `{"reservationId":"`+operationMarker+`"}`)

	if outcome.err != nil {
		t.Fatalf("ExecuteActivity: %v", outcome.err)
	}
	if want := map[string]any{"reserva": operationMarker}; !reflect.DeepEqual(outcome.result.Output, want) {
		t.Fatalf("saída %+v", outcome.result.Output)
	}
	requireInLog(t, outcome.log, `"message":"activity_completed"`, `"operationRef":"op-7f3a"`, `"activity":"http.operation.v1"`)
	if strings.Contains(outcome.log+outcome.metrics, operationMarker) {
		t.Fatalf("o valor saiu no log ou na medida: %s %s", outcome.log, outcome.metrics)
	}
}

func TestOperacaoRecusadaLevaOCodigoAoProcessoENaoAoLog(t *testing.T) {
	outcome := runOperation(t, 409, `{"motivo":"`+operationMarker+`"}`)

	refusal := requireApplicationError(t, outcome.err, errorTypeFailed)
	if detail := detailOf(t, refusal); detail.Code != declaredError || !refusal.NonRetryable() {
		t.Fatalf("detalhe %+v", detail)
	}
	requireInLog(t, outcome.log, `"message":"activity_failed"`, `"code":"operation_error"`, `"operationRef":"op-7f3a"`)
	requireInLog(t, outcome.metrics, `"Connector":"http"`, `"outcome":"refused"`, `"activity":"http.operation.v1"`)
	for _, hidden := range []string{operationMarker, declaredError} {
		if strings.Contains(outcome.log+outcome.metrics, hidden) {
			t.Fatalf("%s saiu no log ou na medida: %s %s", hidden, outcome.log, outcome.metrics)
		}
	}
}

func TestOperacaoForaDoContratoEIncertaEDizOCampo(t *testing.T) {
	outcome := runOperation(t, 200, `{"reservationId":["`+operationMarker+`"]}`)

	refusal := requireApplicationError(t, outcome.err, errorTypeUncertain)
	if message := detailOf(t, refusal).Message; !strings.Contains(message, "campos: reserva") {
		t.Fatalf("mensagem %q", message)
	}
	requireInLog(t, outcome.log, `"code":"response_invalid"`, `"name":"reserva"`)
	if strings.Contains(outcome.log+outcome.metrics, operationMarker) {
		t.Fatalf("o valor saiu no log ou na medida: %s %s", outcome.log, outcome.metrics)
	}
}
