package core

import (
	"context"
	"encoding/json"
	"reflect"
	"testing"
)

var httpOperationV1 = ActivityRef{Name: "http.operation", Version: 1}

const declaredCode = "reservar_produto_409"

// operationInCall é o membro operation como o run-worker o manda.
const operationInCall = `{
  "ref": "Operation_reservar",
  "input": [
    { "name": "codigo", "type": "text", "required": true },
    { "name": "situacao", "type": "choice", "required": false, "options": ["nova", "usada"] }
  ],
  "output": [{ "name": "reserva", "type": "text", "required": true }],
  "http": {
    "method": "POST",
    "path": "/produtos/{codigo}/reservas",
    "contentType": "application/json",
    "input": [
      { "field": "codigo", "in": "path", "name": "codigo" },
      { "field": "situacao", "in": "body", "name": "status" }
    ],
    "output": [{ "field": "reserva", "name": "reservationId" }],
    "faults": [{ "status": 409, "code": "reservar_produto_409" }]
  }
}`

func reservation(method string) *Operation {
	return &Operation{
		Ref:    "Operation_reservar",
		Input:  []OperationField{{Name: "codigo", Type: FieldText, Required: true}},
		Output: []OperationField{},
		HTTP: &HTTPBinding{
			Method: method,
			Path:   "/produtos/{codigo}",
			Input:  []HTTPInput{{Field: "codigo", In: "path", Name: "codigo"}},
		},
	}
}

// nested devolve um campo com tantos níveis quantos os pedidos.
func nested(levels int) OperationField {
	field := OperationField{Name: "fundo", Type: FieldText}
	for range levels - 1 {
		field = OperationField{Name: "nivel", Type: FieldObject, Fields: []OperationField{field}}
	}
	return field
}

func operationFixture() *fixture {
	f := newFixture()
	f.activity.Ref = httpOperationV1
	f.activity.ByOperation = true
	f.activity.Input = validatorFunc(func(map[string]any) []FieldViolation {
		return []FieldViolation{{Name: "catalogo", Message: "o esquema do catálogo não vale aqui"}}
	})
	f.handlers = map[ActivityRef]ActivityHandler{httpOperationV1: f.handler}
	return f
}

func operationRequest(method string) Request {
	request := validRequest()
	request.Activity = httpOperationV1
	request.Input = map[string]any{"codigo": "A-10"}
	request.Operation = reservation(method)
	return request
}

func TestRequestLeAOperacaoDaChamada(t *testing.T) {
	var request Request
	if err := json.Unmarshal([]byte(`{"operation":`+operationInCall+`}`), &request); err != nil {
		t.Fatalf("ler a chamada: %v", err)
	}

	want := &Operation{
		Ref: "Operation_reservar",
		Input: []OperationField{
			{Name: "codigo", Type: FieldText, Required: true},
			{Name: "situacao", Type: FieldChoice, Options: []string{"nova", "usada"}},
		},
		Output: []OperationField{{Name: "reserva", Type: FieldText, Required: true}},
		HTTP: &HTTPBinding{
			Method:      "POST",
			Path:        "/produtos/{codigo}/reservas",
			ContentType: "application/json",
			Input: []HTTPInput{
				{Field: "codigo", In: "path", Name: "codigo"},
				{Field: "situacao", In: "body", Name: "status"},
			},
			Output: []HTTPOutput{{Field: "reserva", Name: "reservationId"}},
			Faults: []HTTPFault{{Status: 409, Code: declaredCode}},
		},
	}
	if !reflect.DeepEqual(request.Operation, want) {
		t.Fatalf("operação lida %+v", request.Operation)
	}
}

func TestRequestSemOperacaoNaoEscreveOMembro(t *testing.T) {
	encoded, err := json.Marshal(validRequest())
	if err != nil {
		t.Fatalf("escrever a chamada: %v", err)
	}
	var members map[string]any
	if err := json.Unmarshal(encoded, &members); err != nil {
		t.Fatalf("ler a chamada: %v", err)
	}
	if _, found := members["operation"]; found {
		t.Fatalf("a chamada sem operação levou o membro: %s", encoded)
	}
}

func TestCheckFieldsConfereObrigatorioTipoEOpcoes(t *testing.T) {
	fields := []OperationField{
		{Name: "codigo", Type: FieldText, Required: true},
		{Name: "quantidade", Type: FieldNumber},
		{Name: "urgente", Type: FieldBoolean},
		{Name: "entrega", Type: FieldDate},
		{Name: "situacao", Type: FieldChoice, Options: []string{"nova", "usada"}},
	}
	cases := []struct {
		name   string
		values map[string]any
		want   []FieldViolation
	}{
		{name: "aceita todos os tipos", values: map[string]any{"codigo": "A", "quantidade": float64(2), "urgente": true, "entrega": "2026-12-26", "situacao": "nova"}},
		{name: "aceita o opcional ausente ou nulo", values: map[string]any{"codigo": "A", "quantidade": nil}},
		{name: "aponta o obrigatório ausente", values: map[string]any{}, want: []FieldViolation{{Name: "codigo", Message: FieldRequired}}},
		{name: "aponta o obrigatório nulo", values: map[string]any{"codigo": nil}, want: []FieldViolation{{Name: "codigo", Message: FieldRequired}}},
		{
			name:   "aponta os tipos errados em ordem de nome",
			values: map[string]any{"codigo": float64(1), "quantidade": "2", "urgente": "sim", "entrega": "26/12/2026", "situacao": "velha"},
			want: []FieldViolation{
				{Name: "codigo", Message: FieldWrongType},
				{Name: "entrega", Message: FieldBadFormat},
				{Name: "quantidade", Message: FieldWrongType},
				{Name: "situacao", Message: FieldNotOption},
				{Name: "urgente", Message: FieldWrongType},
			},
		},
		{name: "aponta o campo não declarado", values: map[string]any{"codigo": "A", "extra": "x"}, want: []FieldViolation{{Name: "extra", Message: FieldUnexpected}}},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := CheckFields(fields, tc.values); !reflect.DeepEqual(got, tc.want) {
				t.Fatalf("violações %+v, esperava %+v", got, tc.want)
			}
		})
	}
}

func orderFields() []OperationField {
	return []OperationField{
		{Name: "cliente", Type: FieldObject, Required: true, Fields: []OperationField{
			{Name: "nome", Type: FieldText, Required: true},
			{Name: "documento", Type: FieldText},
		}},
		{Name: "itens", Type: FieldList, Item: &OperationField{Type: FieldObject, Fields: []OperationField{
			{Name: "codigo", Type: FieldText, Required: true},
			{Name: "quantidade", Type: FieldNumber},
		}}},
		{Name: "etiquetas", Type: FieldList, Item: &OperationField{Type: FieldChoice, Options: []string{"nova", "usada"}}},
	}
}

func TestCheckFieldsDesceNosObjetosENasListas(t *testing.T) {
	customer := map[string]any{"nome": "Oficina Sul"}
	cases := []struct {
		name   string
		values map[string]any
		want   []FieldViolation
	}{
		{name: "aceita o pedido inteiro", values: map[string]any{
			"cliente":   customer,
			"itens":     []any{map[string]any{"codigo": "A-10", "quantidade": float64(2)}, map[string]any{"codigo": "B-20"}},
			"etiquetas": []any{"nova"},
		}},
		{name: "aceita a lista vazia", values: map[string]any{"cliente": customer, "itens": []any{}}},
		{name: "aponta o objeto ausente", values: map[string]any{}, want: []FieldViolation{{Name: "cliente", Message: FieldRequired}}},
		{
			name:   "aponta o que há dentro do objeto",
			values: map[string]any{"cliente": map[string]any{"documento": float64(1), "extra": "x"}},
			want: []FieldViolation{
				{Name: "cliente.documento", Message: FieldWrongType},
				{Name: "cliente.extra", Message: FieldUnexpected},
				{Name: "cliente.nome", Message: FieldRequired},
			},
		},
		{
			name:   "aponta só o primeiro item recusado de cada lista",
			values: map[string]any{"cliente": customer, "itens": []any{map[string]any{"codigo": "A-10"}, map[string]any{}, map[string]any{}}, "etiquetas": []any{"velha", "velha"}},
			want: []FieldViolation{
				{Name: "etiquetas[0]", Message: FieldNotOption},
				{Name: "itens[1].codigo", Message: FieldRequired},
			},
		},
		{
			name:   "aponta o valor que não é objeto nem lista",
			values: map[string]any{"cliente": "Oficina Sul", "itens": map[string]any{}, "etiquetas": []any{nil}},
			want: []FieldViolation{
				{Name: "cliente", Message: FieldWrongType},
				{Name: "etiquetas[0]", Message: FieldWrongType},
				{Name: "itens", Message: FieldWrongType},
			},
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := CheckFields(orderFields(), tc.values); !reflect.DeepEqual(got, tc.want) {
				t.Fatalf("violações %+v, esperava %+v", got, tc.want)
			}
		})
	}
}

func TestDeclaredOnlyTiraOQueOContratoNaoTemEmQualquerNivel(t *testing.T) {
	answered := map[string]any{
		"interno":   true,
		"cliente":   map[string]any{"nome": "Oficina Sul", "documento": nil, "id": float64(7)},
		"itens":     []any{map[string]any{"codigo": "A-10", "deposito": "central"}},
		"etiquetas": "nova",
	}

	want := map[string]any{
		"cliente":   map[string]any{"nome": "Oficina Sul"},
		"itens":     []any{map[string]any{"codigo": "A-10"}},
		"etiquetas": "nova",
	}
	if got := DeclaredOnly(orderFields(), answered); !reflect.DeepEqual(got, want) {
		t.Fatalf("valores %+v, esperava %+v", got, want)
	}
}

func TestRequestLeOObjetoEALista(t *testing.T) {
	const written = `[
	  {"name":"cliente","type":"object","required":true,"fields":[{"name":"nome","type":"text","required":true},{"name":"documento","type":"text","required":false}]},
	  {"name":"itens","type":"list","required":false,"item":{"type":"object","fields":[{"name":"codigo","type":"text","required":true},{"name":"quantidade","type":"number","required":false}]}},
	  {"name":"etiquetas","type":"list","required":false,"item":{"type":"choice","options":["nova","usada"]}}
	]`

	var read []OperationField
	if err := json.Unmarshal([]byte(written), &read); err != nil {
		t.Fatalf("ler os campos: %v", err)
	}
	if want := orderFields(); !reflect.DeepEqual(read, want) {
		t.Fatalf("campos %+v, esperava %+v", read, want)
	}
	if err := (&Operation{Input: read, Output: []OperationField{nested(maxFieldDepth)}}).check(); err != nil {
		t.Fatalf("a operação com objeto e lista foi recusada: %v", err)
	}
}

func TestRunnerConfereAEntradaPelaOperacaoENaoPeloCatalogo(t *testing.T) {
	f := operationFixture()

	if _, err := f.run(context.Background(), operationRequest("POST")); err != nil {
		t.Fatalf("Run: %v", err)
	}

	request := operationRequest("POST")
	request.Input = map[string]any{"codigo": float64(10)}
	_, err := f.run(context.Background(), request)

	invalid := requireActivityError(t, err, KindFailed, CodeInvalidInput)
	if want := []FieldViolation{{Name: "codigo", Message: FieldWrongType}}; !reflect.DeepEqual(invalid.Fields, want) {
		t.Fatalf("campos %+v, esperava %+v", invalid.Fields, want)
	}
	if calls := f.handler.callCount(); calls != 1 {
		t.Fatalf("chamadas ao conector %d, esperava só a da entrada válida", calls)
	}
}

func TestRunnerRecusaAtividadeDeOperacaoSemOperacaoValida(t *testing.T) {
	unknownType := reservation("POST")
	unknownType.Input[0].Type = "lista"
	unknownItem := reservation("POST")
	unknownItem.Input = append(unknownItem.Input, OperationField{Name: "itens", Type: FieldList, Item: &OperationField{Type: FieldObject, Fields: []OperationField{{Name: "codigo", Type: "sku"}}}})
	listOfLists := reservation("POST")
	listOfLists.Input = append(listOfLists.Input, OperationField{Name: "itens", Type: FieldList, Item: &OperationField{Type: FieldList, Item: &OperationField{Type: FieldText}}})
	noItem := reservation("POST")
	noItem.Output = []OperationField{{Name: "itens", Type: FieldList}}
	tooDeep := reservation("POST")
	tooDeep.Output = []OperationField{nested(maxFieldDepth + 1)}
	for name, operation := range map[string]*Operation{
		"ausente": nil, "campo de tipo desconhecido": unknownType, "item com campo de tipo desconhecido": unknownItem,
		"lista de listas": listOfLists, "lista sem o item": noItem, "campos fundos demais": tooDeep,
	} {
		t.Run(name, func(t *testing.T) {
			f := operationFixture()
			request := operationRequest("POST")
			request.Operation = operation

			_, err := f.run(context.Background(), request)

			requireActivityError(t, err, KindFailed, CodeInvalidOperation)
			if calls := f.handler.callCount(); calls != 0 {
				t.Fatalf("o conector foi chamado %d vezes", calls)
			}
		})
	}
}

func TestRunnerRespostaForaDoContratoEIncertaSoNaOperacaoQueGrava(t *testing.T) {
	fields := []FieldViolation{{Name: "reserva", Message: FieldRequired}}
	cases := map[string]Kind{"POST": KindUncertain, "DELETE": KindUncertain, "GET": KindTransient, "HEAD": KindTransient}
	for method, want := range cases {
		t.Run(method, func(t *testing.T) {
			f := operationFixture()
			f.handler.execute = func(context.Context, Request) (Result, error) {
				return Result{}, &CallError{Outcome: CallUnanswered, Code: "response_invalid", Message: "Fora do contrato.", Fields: fields}
			}

			_, err := f.run(context.Background(), operationRequest(method))

			failure := requireActivityError(t, err, want, "response_invalid")
			if !reflect.DeepEqual(failure.Fields, fields) {
				t.Fatalf("campos %+v", failure.Fields)
			}
			if state := f.effects.stateOf(testEffectKey); state != EffectSent {
				t.Fatalf("efeito %q, esperava enviado sem conclusão", state)
			}
		})
	}
}

func TestRunnerRepeteALeituraQueJaTinhaSaido(t *testing.T) {
	for method, sent := range map[string]bool{"GET": true, "POST": false} {
		t.Run(method, func(t *testing.T) {
			f := operationFixture()
			f.effects.effects[testEffectKey] = Effect{Key: testEffectKey, State: EffectSent}

			_, err := f.run(context.Background(), operationRequest(method))

			if sent && err != nil {
				t.Fatalf("a leitura não se repetiu: %v", err)
			}
			if !sent {
				requireActivityError(t, err, KindUncertain, CodeEffectUncertain)
			}
		})
	}
}

func TestRunnerLevaOCodigoDeclaradoForaDoTextoDoErro(t *testing.T) {
	f := operationFixture()
	f.handler.execute = func(context.Context, Request) (Result, error) {
		return Result{}, &CallError{Outcome: CallRefused, Code: "operation_error", DeclaredCode: declaredCode, Message: "O serviço recusou."}
	}

	_, err := f.run(context.Background(), operationRequest("POST"))

	refusal := requireActivityError(t, err, KindFailed, "operation_error")
	if refusal.DeclaredCode != declaredCode {
		t.Fatalf("código declarado %q", refusal.DeclaredCode)
	}
	if text := err.Error(); text != "failed operation_error: O serviço recusou.: call operation_error: O serviço recusou." {
		t.Fatalf("texto do erro, que vai ao log: %q", text)
	}
}
