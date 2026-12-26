package httpcall

import (
	"net/http"
	"reflect"
	"testing"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

func customerField() core.OperationField {
	return core.OperationField{Name: "cliente", Type: core.FieldObject, Fields: []core.OperationField{{Name: "nome", Type: core.FieldText, Required: true}}}
}

func itemsField(name string) core.OperationField {
	return core.OperationField{Name: name, Type: core.FieldList, Item: &core.OperationField{Type: core.FieldObject, Fields: []core.OperationField{
		{Name: "codigo", Type: core.FieldText, Required: true},
		{Name: "quantidade", Type: core.FieldNumber},
	}}}
}

func listOf(name string, item core.FieldType) core.OperationField {
	return core.OperationField{Name: name, Type: core.FieldList, Item: &core.OperationField{Type: item}}
}

func sendingFields(contentType, path string, fields []core.OperationField, places ...core.HTTPInput) *core.Operation {
	return &core.Operation{
		Ref:   "Operation_pedir",
		Input: fields,
		HTTP:  &core.HTTPBinding{Method: http.MethodPost, Path: path, ContentType: contentType, Input: places},
	}
}

func answering(fields []core.OperationField, places ...core.HTTPOutput) *core.Operation {
	return &core.Operation{
		Ref:    "Operation_listar",
		Output: fields,
		HTTP:   &core.HTTPBinding{Method: http.MethodGet, Path: "/pedidos", Output: places},
	}
}

func TestOperacaoMandaObjetoELista(t *testing.T) {
	order := map[string]any{
		"cliente": map[string]any{"nome": "Oficina Sul"},
		"itens":   []any{map[string]any{"codigo": "A-10", "quantidade": float64(2)}, map[string]any{"codigo": "B-20"}},
	}
	statuses := map[string]any{"situacoes": []any{"nova & usada", "em uso"}, "lojas": []any{float64(7), 8.5}}
	filters := []core.OperationField{listOf("situacoes", core.FieldText), listOf("lojas", core.FieldNumber)}
	cases := []struct {
		name      string
		operation *core.Operation
		input     map[string]any
		wantURI   string
		wantBody  string
	}{
		{
			name: "no corpo em JSON",
			operation: sendingFields(contentTypeJSON, "/pedidos", []core.OperationField{customerField(), itemsField("itens")},
				core.HTTPInput{Field: "cliente", In: placeBody, Name: "customer"}, core.HTTPInput{Field: "itens", In: placeBody, Name: "items"}),
			input:    order,
			wantURI:  "/pedidos",
			wantBody: `{"customer":{"nome":"Oficina Sul"},"items":[{"codigo":"A-10","quantidade":2},{"codigo":"B-20"}]}`,
		},
		{
			name: "como o corpo inteiro",
			operation: sendingFields(contentTypeJSON, "/itens", []core.OperationField{itemsField("itens")},
				core.HTTPInput{Field: "itens", In: placeBody}),
			input:    map[string]any{"itens": order["itens"]},
			wantURI:  "/itens",
			wantBody: `[{"codigo":"A-10","quantidade":2},{"codigo":"B-20"}]`,
		},
		{
			name: "a lista simples repete o nome na consulta",
			operation: sendingFields("", "/pedidos", filters,
				core.HTTPInput{Field: "situacoes", In: placeQuery, Name: "status"}, core.HTTPInput{Field: "lojas", In: placeQuery, Name: "store"}),
			input:   statuses,
			wantURI: "/pedidos?status=nova%20%26%20usada&status=em%20uso&store=7&store=8.5",
		},
		{
			name: "a lista vazia não escreve nada na consulta",
			operation: sendingFields("", "/pedidos", filters,
				core.HTTPInput{Field: "situacoes", In: placeQuery, Name: "status"}, core.HTTPInput{Field: "lojas", In: placeQuery, Name: "store"}),
			input:   map[string]any{"situacoes": []any{}},
			wantURI: "/pedidos",
		},
		{
			name: "a lista simples repete o nome no formulário",
			operation: sendingFields(contentTypeForm, "/pedidos", filters,
				core.HTTPInput{Field: "situacoes", In: placeBody, Name: "status"}, core.HTTPInput{Field: "lojas", In: placeBody, Name: "store"}),
			input:    statuses,
			wantURI:  "/pedidos",
			wantBody: "status=nova+%26+usada&status=em+uso&store=7&store=8.5",
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			service := newExternalService(t, http.StatusNoContent, "")

			if _, err := callOperation(service, operationTo(service.URL, tc.operation, tc.input)); err != nil {
				t.Fatalf("Execute: %v", err)
			}

			if received := <-service.received; received.uri != tc.wantURI || received.body != tc.wantBody {
				t.Fatalf("chamada %s com o corpo %s", received.uri, received.body)
			}
		})
	}
}

func TestOperacaoRecusaObjetoEListaOndeNaoCabem(t *testing.T) {
	texts := listOf("codigos", core.FieldText)
	cases := map[string]*core.Operation{
		"lista no caminho":               sendingFields("", "/itens/{ids}", []core.OperationField{texts}, core.HTTPInput{Field: "codigos", In: placePath, Name: "ids"}),
		"lista no cabeçalho":             sendingFields("", "/itens", []core.OperationField{texts}, core.HTTPInput{Field: "codigos", In: placeHeader, Name: "X-Ids"}),
		"objeto na consulta":             sendingFields("", "/itens", []core.OperationField{customerField()}, core.HTTPInput{Field: "cliente", In: placeQuery, Name: "c"}),
		"lista de objetos na consulta":   sendingFields("", "/itens", []core.OperationField{itemsField("itens")}, core.HTTPInput{Field: "itens", In: placeQuery, Name: "i"}),
		"objeto no formulário":           sendingFields(contentTypeForm, "/itens", []core.OperationField{customerField()}, core.HTTPInput{Field: "cliente", In: placeBody, Name: "c"}),
		"lista de objetos no formulário": sendingFields(contentTypeForm, "/itens", []core.OperationField{itemsField("itens")}, core.HTTPInput{Field: "itens", In: placeBody, Name: "i"}),
	}
	for name, operation := range cases {
		t.Run(name, func(t *testing.T) {
			service := newExternalService(t, http.StatusNoContent, "")

			_, err := callOperation(service, operationTo(service.URL, operation, map[string]any{}))

			requireCallError(t, err, core.CallRefused, core.CodeInvalidOperation)
			if len(service.received) != 0 {
				t.Fatal("a chamada saiu com o contrato recusado")
			}
		})
	}
}

func TestOperacaoDevolveObjetoELista(t *testing.T) {
	const items = `[{"codigo":"A-10","quantidade":2,"interno":true},{"codigo":"B-20","quantidade":null}]`
	kept := []any{map[string]any{"codigo": "A-10", "quantidade": float64(2)}, map[string]any{"codigo": "B-20"}}
	cases := []struct {
		name      string
		operation *core.Operation
		body      string
		want      map[string]any
	}{
		{
			name: "dentro da resposta, só com o que o contrato declara",
			operation: answering([]core.OperationField{customerField(), itemsField("itens")},
				core.HTTPOutput{Field: "cliente", Name: "customer"}, core.HTTPOutput{Field: "itens", Name: "items"}),
			body: `{"customer":{"nome":"Oficina Sul","id":7},"items":` + items + `}`,
			want: map[string]any{"cliente": map[string]any{"nome": "Oficina Sul"}, "itens": kept},
		},
		{
			name:      "a lista na raiz",
			operation: answering([]core.OperationField{itemsField("produtos")}, core.HTTPOutput{Field: "produtos"}),
			body:      items,
			want:      map[string]any{"produtos": kept},
		},
		{
			name:      "a lista vazia",
			operation: answering([]core.OperationField{itemsField("produtos")}, core.HTTPOutput{Field: "produtos"}),
			body:      `[]`,
			want:      map[string]any{"produtos": []any{}},
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			service := newExternalService(t, http.StatusOK, tc.body)

			result, err := callOperation(service, operationTo(service.URL, tc.operation, nil))

			if err != nil {
				t.Fatalf("Execute: %v", err)
			}
			if !reflect.DeepEqual(result.Output, tc.want) {
				t.Fatalf("saída %+v, esperava %+v", result.Output, tc.want)
			}
		})
	}
}

func TestOperacaoApontaOCaminhoDoQueFogeDoContrato(t *testing.T) {
	service := newExternalService(t, http.StatusOK, `[{"codigo":"A-10"},{"quantidade":"duas"}]`)
	operation := answering([]core.OperationField{itemsField("produtos")}, core.HTTPOutput{Field: "produtos"})

	_, err := callOperation(service, operationTo(service.URL, operation, nil))

	failure := requireCallError(t, err, core.CallUnanswered, outbound.CodeResponseInvalid)
	want := []core.FieldViolation{
		{Name: "produtos[1].codigo", Message: core.FieldRequired},
		{Name: "produtos[1].quantidade", Message: core.FieldWrongType},
	}
	if !reflect.DeepEqual(failure.Fields, want) {
		t.Fatalf("campos %+v, esperava %+v", failure.Fields, want)
	}
}
