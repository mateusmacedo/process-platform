package httpcall

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"testing"

	"apps/backend/activity-worker/internal/core"
)

const declaredCode = "reservar_produto_409"

type receivedCall struct {
	method string
	uri    string
	header http.Header
	body   string
}

// externalService responde sempre o mesmo e guarda a última chamada recebida.
type externalService struct {
	*httptest.Server
	received chan receivedCall
}

func newExternalService(t *testing.T, status int, body string) *externalService {
	t.Helper()
	service := &externalService{received: make(chan receivedCall, 1)}
	service.Server = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		content, _ := io.ReadAll(r.Body)
		service.received <- receivedCall{method: r.Method, uri: r.RequestURI, header: r.Header.Clone(), body: string(content)}
		w.WriteHeader(status)
		_, _ = io.WriteString(w, body)
	}))
	t.Cleanup(service.Close)
	return service
}

func textField(name string) core.OperationField {
	return core.OperationField{Name: name, Type: core.FieldText}
}

func reservation() *core.Operation {
	return &core.Operation{
		Ref: "Operation_reservar",
		Input: []core.OperationField{
			{Name: "codigo", Type: core.FieldText, Required: true},
			textField("deposito"),
			{Name: "quantidade", Type: core.FieldNumber},
		},
		Output: []core.OperationField{
			{Name: "reserva", Type: core.FieldText, Required: true},
			{Name: "validade", Type: core.FieldDate},
		},
		HTTP: &core.HTTPBinding{
			Method:      "POST",
			Path:        "/produtos/{codigo}/reservas",
			ContentType: contentTypeJSON,
			Input: []core.HTTPInput{
				{Field: "codigo", In: placePath, Name: "codigo"},
				{Field: "deposito", In: placeQuery, Name: "warehouse-id"},
				{Field: "quantidade", In: placeBody, Name: "quantity"},
			},
			Output: []core.HTTPOutput{
				{Field: "reserva", Name: "reservationId"},
				{Field: "validade", Name: "expiresAt"},
			},
			Faults: []core.HTTPFault{{Status: 409, Code: declaredCode}},
		},
	}
}

func operationTo(destination string, operation *core.Operation, input map[string]any) core.Request {
	request := requestTo(destination, input)
	request.Activity = core.ActivityRef{Name: "http.operation", Version: 1}
	request.Operation = operation
	return request
}

func callOperation(service *externalService, request core.Request) (core.Result, error) {
	return NewOperation(allowed(service.Server, &fakeSecrets{value: "Bearer segredo", found: true})).Execute(context.Background(), request)
}

func TestOperacaoPoeCadaCampoNoLugarEDevolveSoOsDeclarados(t *testing.T) {
	service := newExternalService(t, 201, `{"reservationId":"R-1","expiresAt":"2026-12-31","interno":"não declarado"}`)
	input := map[string]any{"codigo": "A-10", "deposito": "SP Leste", "quantidade": float64(2)}

	result, err := callOperation(service, operationTo(service.URL+"/v2", reservation(), input))

	if err != nil {
		t.Fatalf("Execute: %v", err)
	}
	received := <-service.received
	if received.method != "POST" || received.uri != "/v2/produtos/A-10/reservas?warehouse-id=SP%20Leste" {
		t.Fatalf("chamada %s %s", received.method, received.uri)
	}
	if received.body != `{"quantity":2}` || received.header.Get("Content-Type") != contentTypeJSON || received.header.Get("Accept") != contentTypeJSON {
		t.Fatalf("corpo %s com cabeçalhos %v", received.body, received.header)
	}
	want := core.Result{
		Output: map[string]any{"reserva": "R-1", "validade": "2026-12-31"},
		Effect: core.EffectSummary{Summary: "HTTP 201"},
	}
	if !reflect.DeepEqual(result, want) {
		t.Fatalf("resultado %+v, esperava %+v", result, want)
	}
}

func TestOperacaoEscapaOValorDoCaminhoComoUmSegmento(t *testing.T) {
	cases := map[string]struct {
		path  string
		value any
		want  string
	}{
		"barra":                       {path: "/produtos/{codigo}", value: "A/10", want: "/produtos/A%2F10"},
		"espaço e acento":             {path: "/produtos/{codigo}", value: "maçã verde", want: "/produtos/ma%C3%A7%C3%A3%20verde"},
		"consulta e fragmento":        {path: "/produtos/{codigo}", value: "a?b=1#c", want: "/produtos/a%3Fb=1%23c"},
		"escape já escrito":           {path: "/produtos/{codigo}", value: "%2e%2e", want: "/produtos/%252e%252e"},
		"acento no texto do contrato": {path: "/produção/{codigo}", value: "A/10", want: "/produ%C3%A7%C3%A3o/A%2F10"},
		"dentro de um segmento":       {path: "/arquivos/{codigo}.json", value: "a b", want: "/arquivos/a%20b.json"},
		"número grande":               {path: "/produtos/{codigo}", value: float64(12345678901234567000), want: "/produtos/12345678901234567000"},
		"número com fração":           {path: "/produtos/{codigo}", value: 0.0000001, want: "/produtos/0.0000001"},
		"verdadeiro":                  {path: "/produtos/{codigo}", value: true, want: "/produtos/true"},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			service := newExternalService(t, 204, "")
			operation := &core.Operation{
				Ref:   "Operation_ler",
				Input: []core.OperationField{textField("codigo")},
				HTTP: &core.HTTPBinding{
					Method: "GET", Path: tc.path,
					Input: []core.HTTPInput{{Field: "codigo", In: placePath, Name: "codigo"}},
				},
			}

			if _, err := callOperation(service, operationTo(service.URL, operation, map[string]any{"codigo": tc.value})); err != nil {
				t.Fatalf("Execute: %v", err)
			}

			if received := <-service.received; received.uri != tc.want {
				t.Fatalf("caminho %s, esperava %s", received.uri, tc.want)
			}
		})
	}
}

func TestOperacaoRecusaValorQueTrocariaARotaOuOCabecalho(t *testing.T) {
	operation := reservation()
	operation.HTTP.Input[1] = core.HTTPInput{Field: "deposito", In: placeHeader, Name: "X-Deposito"}
	cases := map[string]struct{ field, value string }{
		"caminho vazio":              {"codigo", ""},
		"mesmo diretório":            {"codigo", "."},
		"diretório de cima":          {"codigo", ".."},
		"subida com barra":           {"codigo", "../admin"},
		"subida no meio":             {"codigo", "a/../../admin"},
		"subida com barra ao lado":   {"codigo", `..\admin`},
		"linha nova no cabeçalho":    {"deposito", "SP\r\nX-Papel: admin"},
		"controle nulo no cabeçalho": {"deposito", "SP\x00"},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			service := newExternalService(t, 201, `{"reservationId":"R-1"}`)
			input := map[string]any{"codigo": "A-10", tc.field: tc.value}

			_, err := callOperation(service, operationTo(service.URL, operation, input))

			failure := requireCallError(t, err, core.CallRefused, codeInvalidInput)
			if want := []core.FieldViolation{{Name: tc.field, Message: core.FieldInvalid}}; !reflect.DeepEqual(failure.Fields, want) {
				t.Fatalf("campos %+v", failure.Fields)
			}
			if len(service.received) != 0 {
				t.Fatal("a chamada saiu com o valor recusado")
			}
		})
	}
}

func TestOperacaoMontaOCorpo(t *testing.T) {
	cases := []struct {
		name        string
		contentType string
		places      []core.HTTPInput
		input       map[string]any
		want        string
		wantType    string
	}{
		{
			name: "JSON sem o opcional ausente", contentType: contentTypeJSON,
			places: []core.HTTPInput{{Field: "codigo", In: placeBody, Name: "code"}, {Field: "deposito", In: placeBody, Name: "warehouse"}},
			input:  map[string]any{"codigo": "A", "deposito": nil}, want: `{"code":"A"}`, wantType: contentTypeJSON,
		},
		{
			name: "JSON vazio quando nenhum campo tem valor", contentType: contentTypeJSON,
			places: []core.HTTPInput{{Field: "codigo", In: placeBody, Name: "code"}, {Field: "deposito", In: placeBody, Name: "warehouse"}},
			input:  map[string]any{}, want: `{}`, wantType: contentTypeJSON,
		},
		{
			name: "JSON cuja raiz é o próprio valor", contentType: contentTypeJSON,
			places: []core.HTTPInput{{Field: "codigo", In: placeBody, Name: ""}, {Field: "deposito", In: placeQuery, Name: "w"}},
			input:  map[string]any{"codigo": "A \"10\""}, want: `"A \"10\""`, wantType: contentTypeJSON,
		},
		{
			name: "formulário", contentType: contentTypeForm,
			places: []core.HTTPInput{{Field: "codigo", In: placeBody, Name: "code"}, {Field: "deposito", In: placeBody, Name: "warehouse"}},
			input:  map[string]any{"codigo": "a&b=c", "deposito": "SP Leste"}, want: `code=a%26b%3Dc&warehouse=SP+Leste`, wantType: contentTypeForm,
		},
		{
			name:   "sem corpo",
			places: []core.HTTPInput{{Field: "codigo", In: placeQuery, Name: "code"}, {Field: "deposito", In: placeQuery, Name: "w"}},
			input:  map[string]any{"codigo": "A"},
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			service := newExternalService(t, 204, "")
			operation := &core.Operation{
				Ref:   "Operation_gravar",
				Input: []core.OperationField{textField("codigo"), textField("deposito")},
				HTTP:  &core.HTTPBinding{Method: "POST", Path: "/itens", ContentType: tc.contentType, Input: tc.places},
			}

			if _, err := callOperation(service, operationTo(service.URL, operation, tc.input)); err != nil {
				t.Fatalf("Execute: %v", err)
			}

			received := <-service.received
			if received.body != tc.want || received.header.Get("Content-Type") != tc.wantType {
				t.Fatalf("corpo %s do tipo %q", received.body, received.header.Get("Content-Type"))
			}
		})
	}
}

func TestOperacaoMandaACredencialEAIdempotenciaDaConexao(t *testing.T) {
	service := newExternalService(t, 201, `{"reservationId":"R-1"}`)
	operation := reservation()
	operation.HTTP.Input[1] = core.HTTPInput{Field: "deposito", In: placeHeader, Name: "X-Deposito"}
	request := operationTo(service.URL, operation, map[string]any{"codigo": "A", "deposito": "SP"})
	request.Connection.AuthHeader = "X-Api-Key"
	request.Connection.SecretConfigured = true
	request.Connection.IdempotencyHeader = "Idempotency-Key"

	if _, err := callOperation(service, request); err != nil {
		t.Fatalf("Execute: %v", err)
	}

	header := (<-service.received).header
	if header.Get("X-Api-Key") != "Bearer segredo" || header.Get("Idempotency-Key") != sha256Hex(testEffectKey) || header.Get("X-Deposito") != "SP" {
		t.Fatalf("cabeçalhos %v", header)
	}
}

func TestOperacaoRecusaContratoQueNaoPodeSerChamado(t *testing.T) {
	withHeader := func(name string) func(*core.Request) {
		return func(r *core.Request) {
			r.Operation.HTTP.Input[1] = core.HTTPInput{Field: "deposito", In: placeHeader, Name: name}
		}
	}
	cases := map[string]func(*core.Request){
		"sem operação":                         func(r *core.Request) { r.Operation = nil },
		"sem vínculo HTTP":                     func(r *core.Request) { r.Operation.HTTP = nil },
		"método desconhecido":                  func(r *core.Request) { r.Operation.HTTP.Method = "TRACE" },
		"caminho com outro host":               func(r *core.Request) { r.Operation.HTTP.Path = "//interno/{codigo}" },
		"caminho sem barra":                    func(r *core.Request) { r.Operation.HTTP.Path = "produtos/{codigo}" },
		"caminho que sobe":                     func(r *core.Request) { r.Operation.HTTP.Path = "/a/../{codigo}" },
		"caminho que sobe escapado":            func(r *core.Request) { r.Operation.HTTP.Path = "/a/%2e%2e/{codigo}" },
		"caminho com consulta":                 func(r *core.Request) { r.Operation.HTTP.Path = "/a/{codigo}?x=1" },
		"parâmetro sem campo":                  func(r *core.Request) { r.Operation.HTTP.Path = "/a/{codigo}/{outro}" },
		"lugar que o caminho não tem":          func(r *core.Request) { r.Operation.HTTP.Path = "/a" },
		"lugar desconhecido":                   func(r *core.Request) { r.Operation.HTTP.Input[1].In = "cookie" },
		"consulta sem nome":                    func(r *core.Request) { r.Operation.HTTP.Input[1].Name = "" },
		"campo de entrada sem lugar":           func(r *core.Request) { r.Operation.HTTP.Input = r.Operation.HTTP.Input[:2] },
		"campo de saída sem lugar":             func(r *core.Request) { r.Operation.HTTP.Output = nil },
		"tipo de corpo desconhecido":           func(r *core.Request) { r.Operation.HTTP.ContentType = "text/plain" },
		"cabeçalho de autorização":             withHeader("AUTHORIZATION"),
		"cabeçalho de rastro":                  withHeader("traceparent"),
		"cabeçalho de proxy":                   withHeader("Proxy-Authorization"),
		"cabeçalho com nome inválido":          withHeader("X Deposito"),
		"cabeçalho de autenticação da conexão": withHeader("x-api-key"),
		"cabeçalho de idempotência da conexão": withHeader("idempotency-key"),
		"conexão com cabeçalho inválido":       func(r *core.Request) { r.Connection.AuthHeader = "X Api" },
	}
	for name, change := range cases {
		t.Run(name, func(t *testing.T) {
			service := newExternalService(t, 201, `{"reservationId":"R-1"}`)
			request := operationTo(service.URL, reservation(), map[string]any{"codigo": "A", "deposito": "SP"})
			request.Connection.AuthHeader = "X-Api-Key"
			request.Connection.IdempotencyHeader = "Idempotency-Key"
			change(&request)

			_, err := callOperation(service, request)

			requireCallError(t, err, core.CallRefused, core.CodeInvalidOperation)
			if len(service.received) != 0 {
				t.Fatal("a chamada saiu com o contrato recusado")
			}
		})
	}
}

func TestOperacaoClassificaAResposta(t *testing.T) {
	cases := []struct {
		name     string
		status   int
		body     string
		outcome  core.CallOutcome
		code     string
		declared string
	}{
		{name: "409 declarado", status: 409, outcome: core.CallRefused, code: codeOperationError, declared: declaredCode},
		{name: "404 não declarado", status: 404, outcome: core.CallRefused, code: codeClientError},
		{name: "408 declarado continua como hoje", status: 408, outcome: core.CallRefused, code: codeClientError},
		{name: "429 declarado continua pedindo espera", status: 429, outcome: core.CallNotSent, code: codeThrottled},
		{name: "503 declarado continua incerto", status: 503, outcome: core.CallUnanswered, code: codeServerError},
		{name: "redirecionamento", status: 302, outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "resposta que não é JSON", status: 200, body: "<html>", outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "JSON seguido de outro texto", status: 200, body: `{"reservationId":"R-1"} fim`, outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "resposta vazia", status: 200, outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "raiz que não é objeto", status: 200, body: `["R-1"]`, outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "sem o campo obrigatório", status: 200, body: `{"expiresAt":"2026-12-31"}`, outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "obrigatório nulo", status: 200, body: `{"reservationId":null}`, outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "campo de outro tipo", status: 200, body: `{"reservationId":10}`, outcome: core.CallUnanswered, code: codeResponseInvalid},
		{name: "resposta acima de 1 MiB", status: 200, body: `{"reservationId":"R-1","x":"` + strings.Repeat("a", maxResponseBytes) + `"}`, outcome: core.CallUnanswered, code: codeResponseTooLarge},
		{name: "dados acima de 64 KiB", status: 200, body: `{"reservationId":"` + strings.Repeat("a", maxOutputBytes) + `"}`, outcome: core.CallUnanswered, code: codeResponseTooLarge},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			service := newExternalService(t, tc.status, tc.body)
			operation := reservation()
			operation.HTTP.Faults = []core.HTTPFault{{Status: 408, Code: "e408"}, {Status: 409, Code: declaredCode}, {Status: 429, Code: "e429"}, {Status: 503, Code: "e503"}}

			_, err := callOperation(service, operationTo(service.URL, operation, map[string]any{"codigo": "A"}))

			failure := requireCallError(t, err, tc.outcome, tc.code)
			if failure.DeclaredCode != tc.declared {
				t.Fatalf("código declarado %q, esperava %q", failure.DeclaredCode, tc.declared)
			}
		})
	}
}

func TestOperacaoDizOsCamposForaDoContratoSemOsValores(t *testing.T) {
	const marker = "marca-que-nao-pode-sair"
	service := newExternalService(t, 200, `{"reservationId":["`+marker+`"],"expiresAt":"`+marker+`"}`)

	_, err := callOperation(service, operationTo(service.URL, reservation(), map[string]any{"codigo": marker, "deposito": marker}))

	failure := requireCallError(t, err, core.CallUnanswered, codeResponseInvalid)
	want := []core.FieldViolation{{Name: "reserva", Message: core.FieldWrongType}, {Name: "validade", Message: core.FieldBadFormat}}
	if !reflect.DeepEqual(failure.Fields, want) {
		t.Fatalf("campos %+v", failure.Fields)
	}
	if !strings.Contains(failure.Message, "campos: reserva, validade") || !strings.Contains(failure.Message, "outra vez") {
		t.Fatalf("mensagem %q", failure.Message)
	}
	encoded, _ := json.Marshal(failure.Fields)
	if strings.Contains(err.Error()+string(encoded), marker) {
		t.Fatalf("o valor saiu na falha: %v %s", err, encoded)
	}
}

func TestFieldNamesResumeAListaLonga(t *testing.T) {
	violations := make([]core.FieldViolation, 0, 7)
	for _, name := range []string{"a", "b", "c", "d", "e", "f", "g"} {
		violations = append(violations, core.FieldViolation{Name: name})
	}

	if got := fieldNames(violations); got != "campos: a, b, c, d, e e mais 2" {
		t.Fatalf("resumo %q", got)
	}
}

func TestOperacaoAceitaRespostaSemOsOpcionais(t *testing.T) {
	cases := map[string]struct {
		body   string
		output []core.OperationField
		places []core.HTTPOutput
		want   map[string]any
	}{
		"sem saída, o corpo é ignorado":  {body: "<html>", want: map[string]any{}},
		"corpo vazio, só com opcionais":  {output: []core.OperationField{textField("nome")}, places: []core.HTTPOutput{{Field: "nome", Name: "name"}}, want: map[string]any{}},
		"opcional nulo não vai na saída": {body: `{"name":null}`, output: []core.OperationField{textField("nome")}, places: []core.HTTPOutput{{Field: "nome", Name: "name"}}, want: map[string]any{}},
		"raiz que é o próprio valor": {
			body: `42.5`, output: []core.OperationField{{Name: "saldo", Type: core.FieldNumber, Required: true}},
			places: []core.HTTPOutput{{Field: "saldo", Name: ""}}, want: map[string]any{"saldo": 42.5},
		},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			service := newExternalService(t, 200, tc.body)
			operation := &core.Operation{Ref: "Operation_ler", Output: tc.output, HTTP: &core.HTTPBinding{Method: "GET", Path: "/saldo", Output: tc.places}}

			result, err := callOperation(service, operationTo(service.URL, operation, nil))

			if err != nil {
				t.Fatalf("Execute: %v", err)
			}
			if !reflect.DeepEqual(result.Output, tc.want) {
				t.Fatalf("saída %+v, esperava %+v", result.Output, tc.want)
			}
		})
	}
}

type brokenBody struct{}

func (brokenBody) Read([]byte) (int, error) { return 0, errors.New("a conexão caiu") }

func TestReadOutputRespostaInterrompidaFicaSemResposta(t *testing.T) {
	_, err := readOutput(reservation(), brokenBody{})

	requireCallError(t, err, core.CallUnanswered, codeNoResponse)
}

func TestOperacaoRecusaDestinoInternoEFalhaSemSair(t *testing.T) {
	connector := NewOperation(New(&fakeSecrets{}, Options{}))

	_, err := connector.Execute(context.Background(), operationTo("http://127.0.0.1", reservation(), map[string]any{"codigo": "A"}))

	requireCallError(t, err, core.CallRefused, codeDestinationBlocked)
}
