package soapcall

import (
	"context"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"reflect"
	"strings"
	"testing"

	"go.opentelemetry.io/otel"
	"go.opentelemetry.io/otel/propagation"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

const (
	stock     = "urn:estoque"
	textXML   = "text/xml; charset=utf-8"
	envelope1 = "http://schemas.xmlsoap.org/soap/envelope/"
	envelope2 = "http://www.w3.org/2003/05/soap-envelope"
)

type oneSecret struct{}

func (oneSecret) ConnectionSecret(context.Context, string, string) (string, bool, error) {
	return "Bearer segredo", true, nil
}

// soapService responde sempre o mesmo e guarda o último pedido.
type soapService struct {
	*httptest.Server
	status      int
	contentType string
	answer      string
	method      string
	target      string
	header      http.Header
	body        string
}

func newSOAPService(t *testing.T) *soapService {
	t.Helper()
	service := &soapService{status: http.StatusOK, contentType: textXML}
	service.Server = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		service.method, service.target, service.header, service.body = r.Method, r.RequestURI, r.Header.Clone(), string(body)
		w.Header().Set("Content-Type", service.contentType)
		w.WriteHeader(service.status)
		_, _ = io.WriteString(w, service.answer)
	}))
	t.Cleanup(service.Close)
	return service
}

func (s *soapService) execute(request core.Request) (core.Result, error) {
	client := outbound.New(oneSecret{}, outbound.Options{PrivateAllowlist: []string{s.Listener.Addr().String()}})
	request.Connection.Destination = s.URL + request.Connection.Destination
	return New(client).Execute(context.Background(), request)
}

func stockName(name string) core.ElementName {
	return core.ElementName{Name: name, Namespace: stock}
}

func stockPart(path, name string) core.SOAPPart {
	return core.SOAPPart{Path: path, ElementName: stockName(name)}
}

// reservation é a operação com um campo de cada forma, na ordem em que o
// serviço espera os elementos, que não é a dos campos.
func reservation() *core.Operation {
	itemField := core.OperationField{Type: core.FieldObject, Fields: []core.OperationField{{Name: "codigo", Type: core.FieldText, Required: true}}}
	return &core.Operation{
		Ref: "Operation_1",
		Input: []core.OperationField{
			{Name: "itens", Type: core.FieldList, Item: &itemField},
			{Name: "codigo", Type: core.FieldText, Required: true},
			{Name: "quantidade", Type: core.FieldNumber},
			{Name: "urgente", Type: core.FieldBoolean},
			{Name: "observacao", Type: core.FieldText},
			{Name: "cliente", Type: core.FieldObject, Fields: []core.OperationField{{Name: "nome", Type: core.FieldText}}},
			{Name: "etiquetas", Type: core.FieldList, Item: &core.OperationField{Type: core.FieldText}},
		},
		Output: []core.OperationField{
			{Name: "reserva", Type: core.FieldText, Required: true},
			{Name: "saldo", Type: core.FieldNumber},
		},
		SOAP: &core.SOAPBinding{
			Version: version11,
			Action:  "urn:estoque/Reservar",
			Input: core.SOAPMessage{Element: stockName("ReservarProduto"), Parts: []core.SOAPPart{
				stockPart("codigo", "Codigo"), stockPart("quantidade", "Quantidade"), stockPart("urgente", "Urgente"), stockPart("observacao", "Observacao"),
				{Path: "cliente", ElementName: core.ElementName{Name: "Cliente", Namespace: "urn:cliente"}}, {Path: "cliente.nome", ElementName: core.ElementName{Name: "Nome"}},
				stockPart("itens", "Item"), stockPart("itens.codigo", "Sku"), stockPart("etiquetas", "Etiqueta"),
			}},
			Output: &core.SOAPMessage{Element: stockName("ReservarProdutoResponse"), Parts: []core.SOAPPart{stockPart("reserva", "Reserva"), stockPart("saldo", "Saldo")}},
			Faults: []core.SOAPFault{{Element: stockName("SemSaldo"), Code: "sem_saldo"}},
		},
	}
}

func requestOf(operation *core.Operation, input map[string]any) core.Request {
	return core.Request{
		WorkspaceID: "ws", EffectKey: "ws/run/act/1", Input: input, Operation: operation,
		Connection: core.Connection{ID: "c1", Type: core.ConnectionHTTP, AuthHeader: "Authorization", SecretConfigured: true, IdempotencyHeader: "Idempotency-Key"},
	}
}

func fullInput() map[string]any {
	return map[string]any{
		"codigo": `A<1> & "ção"`, "quantidade": 1e21, "urgente": false, "observacao": nil,
		"cliente":   map[string]any{"nome": "Ana"},
		"itens":     []any{map[string]any{"codigo": "S-1"}, map[string]any{"codigo": "S-2"}},
		"etiquetas": []any{"frágil", "azul"},
	}
}

func inEnvelope(body string) string {
	return `<s:Envelope xmlns:s="` + envelope1 + `"><s:Header/><s:Body>` + body + `</s:Body></s:Envelope>`
}

func reserved(members string) string {
	return inEnvelope(`<e:ReservarProdutoResponse xmlns:e="` + stock + `">` + members + `</e:ReservarProdutoResponse>`)
}

func requireCallError(t *testing.T, err error, outcome core.CallOutcome, code string) *core.CallError {
	t.Helper()
	var failure *core.CallError
	if !errors.As(err, &failure) {
		t.Fatalf("erro %v, esperava CallError", err)
	}
	if failure.Outcome != outcome || failure.Code != code {
		t.Fatalf("falha %v %s, esperava %v %s", failure.Outcome, failure.Code, outcome, code)
	}
	return failure
}

func TestExecuteEscreveOEnvelopeDeCadaVersao(t *testing.T) {
	cases := []struct{ version, contentType, action, golden string }{
		{version11, "text/xml; charset=utf-8", `"urn:estoque/Reservar"`, "testdata/envelope-1.1.xml"},
		{version12, `application/soap+xml; action="urn:estoque/Reservar"; charset=utf-8`, "", "testdata/envelope-1.2.xml"},
	}
	for _, tc := range cases {
		t.Run(tc.version, func(t *testing.T) {
			golden, err := os.ReadFile(tc.golden)
			if err != nil {
				t.Fatalf("arquivo de exemplo: %v", err)
			}
			service := newSOAPService(t)
			service.answer = reserved("<e:Reserva>R-1</e:Reserva><e:Saldo>7.50</e:Saldo><e:Interno>x</e:Interno>")
			operation := reservation()
			operation.SOAP.Version = tc.version
			request := requestOf(operation, fullInput())
			request.Connection.Destination = "/Estoque.asmx?tenant=1"

			result, err := service.execute(request)

			if err != nil {
				t.Fatalf("Execute: %v", err)
			}
			if want := map[string]any{"reserva": "R-1", "saldo": 7.5}; !reflect.DeepEqual(result.Output, want) || result.Effect.Summary != "HTTP 200" {
				t.Errorf("resultado %+v", result)
			}
			if service.body != string(golden) {
				t.Errorf("envelope:\n%s\nesperava:\n%s", service.body, golden)
			}
			got := []string{service.method, service.target, service.header.Get("Content-Type"), service.header.Get("SOAPAction"), service.header.Get("Authorization")}
			if want := []string{"POST", "/Estoque.asmx?tenant=1", tc.contentType, tc.action, "Bearer segredo"}; !reflect.DeepEqual(got, want) {
				t.Errorf("pedido %q, esperava %q", got, want)
			}
			if len(service.header.Get("Idempotency-Key")) != 64 {
				t.Errorf("idempotência %q", service.header.Get("Idempotency-Key"))
			}
		})
	}
}

func TestExecuteSemAcaoAindaMandaOCabecalhoDo11(t *testing.T) {
	cases := map[string]struct {
		contentType string
		action      []string
	}{
		version11: {"text/xml; charset=utf-8", []string{`""`}},
		version12: {"application/soap+xml; charset=utf-8", nil},
	}
	for version, tc := range cases {
		t.Run(version, func(t *testing.T) {
			service := newSOAPService(t)
			service.answer = reserved("<e:Reserva>R-1</e:Reserva>")
			operation := reservation()
			operation.SOAP.Version, operation.SOAP.Action = version, ""

			_, err := service.execute(requestOf(operation, map[string]any{"codigo": "A"}))

			if err != nil || service.header.Get("Content-Type") != tc.contentType || !reflect.DeepEqual(service.header.Values("SOAPAction"), tc.action) {
				t.Fatalf("Execute = %v, cabeçalhos %v", err, service.header)
			}
		})
	}
}

func TestExecuteNaoEnviaContextoDeTrace(t *testing.T) {
	previousPropagator, previousProvider := otel.GetTextMapPropagator(), otel.GetTracerProvider()
	t.Cleanup(func() {
		otel.SetTextMapPropagator(previousPropagator)
		otel.SetTracerProvider(previousProvider)
	})
	otel.SetTextMapPropagator(propagation.NewCompositeTextMapPropagator(propagation.TraceContext{}, propagation.Baggage{}))
	provider := sdktrace.NewTracerProvider()
	otel.SetTracerProvider(provider)
	ctx, span := provider.Tracer("teste").Start(context.Background(), "atividade")
	defer span.End()
	service := newSOAPService(t)
	service.answer = reserved("<e:Reserva>R-1</e:Reserva>")
	client := outbound.New(oneSecret{}, outbound.Options{PrivateAllowlist: []string{service.Listener.Addr().String()}})
	request := requestOf(reservation(), map[string]any{"codigo": "A"})
	request.Connection.Destination = service.URL

	_, err := New(client).Execute(ctx, request)

	if err != nil || service.header.Get("Traceparent") != "" || service.header.Get("Baggage") != "" {
		t.Fatalf("Execute = %v, cabeçalhos %v", err, service.header)
	}
}

func TestExecuteRecusaOTextoQueNaoCabeNoXML(t *testing.T) {
	cases := map[string]map[string]any{
		"codigo":          {"codigo": "A\x00B"},
		"itens[1].codigo": {"codigo": "A", "itens": []any{map[string]any{"codigo": "S-1"}, map[string]any{"codigo": "\x1b"}}},
		"cliente.nome":    {"codigo": "A", "cliente": map[string]any{"nome": "\uFFFE"}},
		"etiquetas[0]":    {"codigo": "A", "etiquetas": []any{"\xff"}},
	}
	for field, input := range cases {
		t.Run(field, func(t *testing.T) {
			service := newSOAPService(t)

			_, err := service.execute(requestOf(reservation(), input))

			failure := requireCallError(t, err, core.CallRefused, outbound.CodeInvalidInput)
			if want := []core.FieldViolation{{Name: field, Message: core.FieldInvalid}}; !reflect.DeepEqual(failure.Fields, want) || service.method != "" {
				t.Fatalf("campos %+v, chamada %q", failure.Fields, service.method)
			}
		})
	}
}

func TestExecuteRecusaOContratoQueNaoSabeChamar(t *testing.T) {
	cases := map[string]func(*core.Request){
		"sem operação":              func(r *core.Request) { r.Operation = nil },
		"sem vínculo SOAP":          func(r *core.Request) { r.Operation.SOAP = nil },
		"com os dois transportes":   func(r *core.Request) { r.Operation.HTTP = &core.HTTPBinding{} },
		"versão desconhecida":       func(r *core.Request) { r.Operation.SOAP.Version = "2.0" },
		"ação que fecha as aspas":   func(r *core.Request) { r.Operation.SOAP.Action = `urn:a"; x="` },
		"ação com quebra de linha":  func(r *core.Request) { r.Operation.SOAP.Action = "urn:a\r\nX-Injetado: 1" },
		"cabeçalho da conexão ruim": func(r *core.Request) { r.Connection.AuthHeader = "Nome Ruim" },
		"elemento que injeta outro": func(r *core.Request) { r.Operation.SOAP.Input.Element.Name = "a><b" },
		"elemento com prefixo":      func(r *core.Request) { r.Operation.SOAP.Input.Parts[0].Name = "e:Codigo" },
		"espaço de nomes ruim":      func(r *core.Request) { r.Operation.SOAP.Input.Parts[0].Namespace = "urn:\x00" },
		"campo sem parte":           func(r *core.Request) { r.Operation.SOAP.Input.Parts = r.Operation.SOAP.Input.Parts[1:] },
		"parte sem campo":           func(r *core.Request) { r.Operation.SOAP.Input.Parts[0].Path = "outro" },
		"parte repetida": func(r *core.Request) {
			r.Operation.SOAP.Input.Parts = append(r.Operation.SOAP.Input.Parts, stockPart("codigo", "Codigo"))
		},
		"parte de dentro sem a de fora": func(r *core.Request) {
			parts := r.Operation.SOAP.Input.Parts
			r.Operation.SOAP.Input.Parts = append(parts[:4:4], parts[5:]...)
		},
		"parte de dentro ausente": func(r *core.Request) {
			parts := r.Operation.SOAP.Input.Parts
			r.Operation.SOAP.Input.Parts = append(parts[:5:5], parts[6:]...)
		},
		"saída sem parte":            func(r *core.Request) { r.Operation.SOAP.Output.Parts = nil },
		"campo de saída sem lugar":   func(r *core.Request) { r.Operation.SOAP.Output = nil },
		"elemento de saída inválido": func(r *core.Request) { r.Operation.SOAP.Output.Element.Name = "" },
	}
	for name, change := range cases {
		t.Run(name, func(t *testing.T) {
			service := newSOAPService(t)
			request := requestOf(reservation(), map[string]any{"codigo": "A"})
			change(&request)

			_, err := service.execute(request)

			requireCallError(t, err, core.CallRefused, core.CodeInvalidOperation)
			if service.method != "" {
				t.Fatal("o serviço foi chamado")
			}
		})
	}
}

func TestExecuteRecusaODestinoEAFalhaDeTransporte(t *testing.T) {
	client := outbound.New(oneSecret{}, outbound.Options{})
	cases := map[string]string{"ftp://api.exemplo.com": outbound.CodeInvalidDestination, "http://127.0.0.1": outbound.CodeDestinationBlocked}
	for destination, code := range cases {
		request := requestOf(reservation(), map[string]any{"codigo": "A"})
		request.Connection.Destination = destination

		_, err := New(client).Execute(context.Background(), request)

		requireCallError(t, err, core.CallRefused, code)
	}
}

const faultText = "marca-do-fault"

func fault11(code, detail string) string {
	return inEnvelope(`<s:Fault>` + code + `<faultstring>` + faultText + `</faultstring>` + detail + `</s:Fault>`)
}

func fault12(code, detail string) string {
	return `<s:Envelope xmlns:s="` + envelope2 + `"><s:Body><s:Fault><s:Code><s:Value>` + code + `</s:Value></s:Code><s:Reason><s:Text>` + faultText + `</s:Text></s:Reason>` + detail + `</s:Fault></s:Body></s:Envelope>`
}

func faultFailureOf(t *testing.T, status int, answer string, outcome core.CallOutcome, code string) *core.CallError {
	t.Helper()
	service := newSOAPService(t)
	service.status, service.answer = status, answer

	_, err := service.execute(requestOf(reservation(), map[string]any{"codigo": "A"}))

	failure := requireCallError(t, err, outcome, code)
	if strings.Contains(err.Error(), faultText) || strings.Contains(failure.Message, faultText) {
		t.Fatalf("o texto do Fault saiu na falha %+v", failure)
	}
	return failure
}

func TestExecuteLevaOCodigoDoFaultDeclarado(t *testing.T) {
	const server = `<faultcode>s:Server</faultcode>`
	declared := `<e:SemSaldo xmlns:e="` + stock + `">` + faultText + `</e:SemSaldo>`
	cases := []struct {
		name, answer string
		status       int
	}{
		{"1.1 com Server e 500", fault11(server, `<detail>`+declared+`</detail>`), 500},
		{"1.1 com 200", fault11(server, `<detail>`+declared+`</detail>`), 200},
		{"1.1 sem código", fault11("", `<detail>`+declared+`</detail>`), 500},
		{"1.2 com Sender e 400", fault12("s:Sender", `<s:Detail>`+declared+`</s:Detail>`), 400},
		{"1.2 com Receiver e 500", fault12("s:Receiver", `<s:Detail>`+declared+`</s:Detail>`), 500},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			failure := faultFailureOf(t, tc.status, tc.answer, core.CallRefused, outbound.CodeOperationError)

			if failure.DeclaredCode != "sem_saldo" {
				t.Fatalf("falha %+v", failure)
			}
		})
	}
}

func TestExecuteClassificaOFaultNaoDeclaradoPeloCodigo(t *testing.T) {
	code11 := func(code string) string { return fault11(`<faultcode>`+code+`</faultcode>`, "") }
	cases := []struct {
		name, answer string
		outcome      core.CallOutcome
	}{
		{"1.1 Client", code11("s:Client"), core.CallRefused},
		{"1.1 Client com o específico", code11("s:Client.Autenticacao"), core.CallRefused},
		{"1.1 Client sem prefixo e com espaços", code11("\n Client\n"), core.CallRefused},
		{"1.1 Client no espaço do envelope", fault11(`<s:faultcode>s:Client</s:faultcode>`, ""), core.CallRefused},
		{"1.1 VersionMismatch", code11("s:VersionMismatch"), core.CallRefused},
		{"1.1 MustUnderstand", code11("s:MustUnderstand"), core.CallRefused},
		{"1.1 Client com detalhe não declarado", fault11(`<faultcode>s:Client</faultcode>`, `<detail><SemSaldo>x</SemSaldo></detail>`), core.CallRefused},
		{"1.1 Server", code11("s:Server"), core.CallUnanswered},
		{"1.1 Server com o específico", code11("s:Server.Client"), core.CallUnanswered},
		{"1.1 código do serviço", code11("est:E-1042"), core.CallUnanswered},
		{"1.1 código vazio", code11(""), core.CallUnanswered},
		{"1.1 sem código", fault11("", ""), core.CallUnanswered},
		{"1.2 Sender", fault12("s:Sender", ""), core.CallRefused},
		{"1.2 VersionMismatch", fault12("s:VersionMismatch", ""), core.CallRefused},
		{"1.2 MustUnderstand", fault12("s:MustUnderstand", ""), core.CallRefused},
		{"1.2 DataEncodingUnknown", fault12("s:DataEncodingUnknown", ""), core.CallRefused},
		{"1.2 Receiver", fault12("s:Receiver", ""), core.CallUnanswered},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			failure := faultFailureOf(t, 500, tc.answer, tc.outcome, codeFault)

			if failure.DeclaredCode != "" {
				t.Fatalf("falha %+v", failure)
			}
		})
	}
}

func TestExecuteClassificaOEstadoSemEnvelope(t *testing.T) {
	big := strings.Repeat("a", 1024*1024+1)
	cases := []struct {
		name, answer, code string
		status             int
		outcome            core.CallOutcome
	}{
		{"429 com Fault", inEnvelope(`<s:Fault/>`), outbound.CodeThrottled, 429, core.CallNotSent},
		{"503 de um balanceador", "<html><body>fora</body></html>", outbound.CodeServerError, 503, core.CallUnanswered},
		{"404 maior que o limite", big, outbound.CodeClientError, 404, core.CallRefused},
		{"302 para o login", "", outbound.CodeResponseInvalid, 302, core.CallUnanswered},
		{"200 maior que o limite", big, outbound.CodeResponseTooLarge, 200, core.CallUnanswered},
		{"200 com página", "<html><body>entre</body></html>", outbound.CodeResponseInvalid, 200, core.CallUnanswered},
		{"200 vazio", "", outbound.CodeResponseInvalid, 200, core.CallUnanswered},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			service := newSOAPService(t)
			service.status, service.answer = tc.status, tc.answer

			_, err := service.execute(requestOf(reservation(), map[string]any{"codigo": "A"}))

			requireCallError(t, err, tc.outcome, tc.code)
		})
	}
}

func TestExecuteDaOperacaoQueNaoResponde(t *testing.T) {
	cases := map[string]struct {
		answer string
		valid  bool
	}{
		"corpo vazio":    {" \n", true},
		"envelope vazio": {inEnvelope(""), true},
		"página":         {"<html/>", false},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			service := newSOAPService(t)
			service.status, service.answer = http.StatusAccepted, tc.answer
			operation := reservation()
			operation.Output, operation.SOAP.Output = nil, nil

			result, err := service.execute(requestOf(operation, map[string]any{"codigo": "A"}))

			if !tc.valid {
				requireCallError(t, err, core.CallUnanswered, outbound.CodeResponseInvalid)
				return
			}
			if err != nil || len(result.Output) != 0 {
				t.Fatalf("Execute = %+v, %v", result, err)
			}
		})
	}
}
