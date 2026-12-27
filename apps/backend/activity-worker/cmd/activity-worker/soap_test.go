package main

import (
	"reflect"
	"strings"
	"testing"

	"apps/backend/activity-worker/internal/core"
)

const stockNamespace = "urn:estoque"

func soapReservationRequest(destination string) core.Request {
	part := func(path, name string) core.SOAPPart {
		return core.SOAPPart{Path: path, ElementName: core.ElementName{Name: name, Namespace: stockNamespace}}
	}
	request := reservationRequest(destination)
	request.Activity = soapCallV1
	request.Operation.HTTP = nil
	request.Operation.SOAP = &core.SOAPBinding{
		Version: "1.1",
		Action:  "urn:estoque/Reservar",
		Input:   core.SOAPMessage{Element: core.ElementName{Name: "Reservar", Namespace: stockNamespace}, Parts: []core.SOAPPart{part("codigo", "Codigo")}},
		Output:  &core.SOAPMessage{Element: core.ElementName{Name: "Reservado", Namespace: stockNamespace}, Parts: []core.SOAPPart{part("reserva", "Reserva")}},
		Faults:  []core.SOAPFault{{Element: core.ElementName{Name: "SemSaldo", Namespace: stockNamespace}, Code: declaredError}},
	}
	return request
}

func withCredential(destination string) core.Request {
	request := soapReservationRequest(destination)
	request.Connection.AuthHeader = "Authorization"
	request.Connection.SecretConfigured = true
	return request
}

func soapAnswer(body string) string {
	return `<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:e="` + stockNamespace + `"><s:Body>` + body + `</s:Body></s:Envelope>`
}

func requireHidden(t *testing.T, outcome operationOutcome, hidden ...string) {
	t.Helper()
	for _, text := range hidden {
		if strings.Contains(outcome.log+outcome.metrics, text) {
			t.Fatalf("%s saiu no log ou na medida: %s %s", text, outcome.log, outcome.metrics)
		}
	}
}

func TestChamadaSOAPConcluidaSaiNaMedidaDoSOAPSemOsValores(t *testing.T) {
	answer := soapAnswer(`<e:Reservado><e:Reserva>` + operationMarker + `</e:Reserva></e:Reservado>`)

	outcome := runAgainst(t, soapReservationRequest, 200, answer)

	if outcome.err != nil {
		t.Fatalf("ExecuteActivity: %v", outcome.err)
	}
	if want := map[string]any{"reserva": operationMarker}; !reflect.DeepEqual(outcome.result.Output, want) {
		t.Fatalf("saída %+v", outcome.result.Output)
	}
	requireInLog(t, outcome.log, `"message":"activity_completed"`, `"operationRef":"op-7f3a"`, `"activity":"soap.call.v1"`)
	requireInLog(t, outcome.metrics, `"Connector":"soap"`, `"activity":"soap.call.v1"`)
	requireHidden(t, outcome, operationMarker)
}

func TestFaultDeclaradoLevaOCodigoAoProcessoENaoAoLog(t *testing.T) {
	answer := soapAnswer(`<s:Fault><faultcode>s:Client</faultcode><faultstring>` + operationMarker + `</faultstring><detail><e:SemSaldo>` + operationMarker + `</e:SemSaldo></detail></s:Fault>`)

	outcome := runAgainst(t, soapReservationRequest, 500, answer)

	refusal := requireApplicationError(t, outcome.err, errorTypeFailed)
	if detail := detailOf(t, refusal); detail.Code != declaredError || !refusal.NonRetryable() || strings.Contains(detail.Message, operationMarker) {
		t.Fatalf("detalhe %+v", detail)
	}
	requireInLog(t, outcome.log, `"message":"activity_failed"`, `"code":"operation_error"`, `"operationRef":"op-7f3a"`)
	requireInLog(t, outcome.metrics, `"Connector":"soap"`, `"outcome":"refused"`)
	requireHidden(t, outcome, operationMarker, declaredError)
}

func TestFaultNaoDeclaradoSaiComoSoapFaultSemOTexto(t *testing.T) {
	cases := map[string]struct{ faultCode, errorType, outcome string }{
		"recusa da mensagem":        {"s:Client", errorTypeFailed, "refused"},
		"falha no processamento":    {"s:Server", errorTypeUncertain, "unanswered"},
		"código próprio do serviço": {"e:E-1042", errorTypeUncertain, "unanswered"},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			answer := soapAnswer(`<s:Fault><faultcode>` + tc.faultCode + `</faultcode><faultstring>` + operationMarker + `</faultstring></s:Fault>`)

			outcome := runAgainst(t, soapReservationRequest, 500, answer)

			failure := requireApplicationError(t, outcome.err, tc.errorType)
			if !failure.NonRetryable() || strings.Contains(detailOf(t, failure).Message, operationMarker) {
				t.Fatalf("falha %v", failure)
			}
			requireInLog(t, outcome.log, `"message":"activity_failed"`, `"code":"soap_fault"`)
			requireInLog(t, outcome.metrics, `"Connector":"soap"`, `"outcome":"`+tc.outcome+`"`)
			requireHidden(t, outcome, operationMarker, "E-1042")
		})
	}
}

func TestCredencialDaConexaoSOAPNaoSaiNoLogNemNaMedida(t *testing.T) {
	fault := func(detail string) string {
		return soapAnswer(`<s:Fault><faultcode>s:Client</faultcode><faultstring>` + operationCredential + `</faultstring>` + detail + `</s:Fault>`)
	}
	cases := map[string]struct {
		status int
		answer string
		logged string
	}{
		"chamada concluída":   {200, soapAnswer(`<e:Reservado><e:Reserva>` + operationCredential + `</e:Reserva></e:Reservado>`), "activity_completed"},
		"Fault declarado":     {500, fault(`<detail><e:SemSaldo>` + operationCredential + `</e:SemSaldo></detail>`), "activity_failed"},
		"Fault não declarado": {500, fault(""), "activity_failed"},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			outcome := runAgainst(t, withCredential, tc.status, tc.answer)

			if outcome.authorization != operationCredential {
				t.Fatalf("o serviço recebeu %q", outcome.authorization)
			}
			requireInLog(t, outcome.log, `"message":"`+tc.logged+`"`)
			requireHidden(t, outcome, operationCredential, operationMarker)
		})
	}
}
