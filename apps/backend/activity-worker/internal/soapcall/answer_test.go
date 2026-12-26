package soapcall

import (
	"io"
	"net/http"
	"reflect"
	"strings"
	"testing"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

func answerWith(t *testing.T, contentType, content string, fields []core.OperationField, parts []core.SOAPPart) (map[string]any, error) {
	t.Helper()
	operation := &core.Operation{Output: fields, SOAP: &core.SOAPBinding{
		Version: version11,
		Input:   core.SOAPMessage{Element: stockName("Consultar")},
		Output:  &core.SOAPMessage{Element: stockName("ReservarProdutoResponse"), Parts: parts},
	}}
	conferred, known := layoutOf(core.Request{Operation: operation})
	if !known {
		t.Fatal("o vínculo do teste não é um contrato que se chame")
	}
	return conferred.readAnswer(&http.Response{
		StatusCode: http.StatusOK,
		Header:     http.Header{"Content-Type": {contentType}},
		Body:       io.NopCloser(strings.NewReader(content)),
	})
}

func TestReadAnswerConverteOValorDeCadaTipo(t *testing.T) {
	cases := []struct {
		name, text string
		kind       core.FieldType
		want       any
	}{
		{"texto como veio", " a  b ", core.FieldText, " a  b "},
		{"texto vazio", "", core.FieldText, ""},
		{"texto em CDATA", "<![CDATA[<b> & c]]>", core.FieldText, "<b> & c"},
		{"número", " +7.50\n", core.FieldNumber, 7.5},
		{"número com expoente", "1.5E3", core.FieldNumber, 1500.0},
		{"número vazio", " ", core.FieldNumber, nil},
		{"verdadeiro", "true", core.FieldBoolean, true},
		{"verdadeiro em número", "1", core.FieldBoolean, true},
		{"falso", "false", core.FieldBoolean, false},
		{"falso em número", "0", core.FieldBoolean, false},
		{"data", "2026-12-26", core.FieldDate, "2026-12-26"},
		{"data com fuso", "2026-12-26-03:00", core.FieldDate, "2026-12-26"},
		{"data em UTC", "2026-12-26Z", core.FieldDate, "2026-12-26"},
		{"escolha", "\n azul ", core.FieldChoice, "azul"},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			fields := []core.OperationField{{Name: "valor", Type: tc.kind, Options: []string{"azul"}}}

			got, err := answerWith(t, textXML, reserved("<e:Valor>"+tc.text+"</e:Valor>"), fields, []core.SOAPPart{stockPart("valor", "Valor")})

			if err != nil || got["valor"] != tc.want {
				t.Fatalf("valor = %#v, %v", got["valor"], err)
			}
		})
	}
}

func TestReadAnswerRecusaOValorForaDoContrato(t *testing.T) {
	cases := []struct {
		name, members string
		kind          core.FieldType
	}{
		{"número em hexadecimal", "<e:Valor>0x1p4</e:Valor>", core.FieldNumber},
		{"número infinito", "<e:Valor>INF</e:Valor>", core.FieldNumber},
		{"número fora do limite", "<e:Valor>1e999</e:Valor>", core.FieldNumber},
		{"booleano por extenso", "<e:Valor>sim</e:Valor>", core.FieldBoolean},
		{"data com hora", "<e:Valor>2026-12-26T10:00:00Z</e:Valor>", core.FieldDate},
		{"fora das opções", "<e:Valor>verde</e:Valor>", core.FieldChoice},
		{"repetido", "<e:Valor>a</e:Valor><e:Valor>b</e:Valor>", core.FieldText},
		{"com outro elemento dentro", "<e:Valor><e:X/></e:Valor>", core.FieldText},
		{"ausente", "", core.FieldText},
		{"de outro espaço de nomes", `<Valor xmlns="urn:outro">a</Valor>`, core.FieldText},
		{"nulo", `<e:Valor xmlns:i="http://www.w3.org/2001/XMLSchema-instance" i:nil="true">a</e:Valor>`, core.FieldText},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			fields := []core.OperationField{{Name: "valor", Type: tc.kind, Required: true, Options: []string{"azul"}}}

			_, err := answerWith(t, textXML, reserved(tc.members), fields, []core.SOAPPart{stockPart("valor", "Valor")})

			failure := requireCallError(t, err, core.CallUnanswered, outbound.CodeResponseInvalid)
			if !strings.Contains(failure.Message, "valor") {
				t.Fatalf("mensagem sem o campo: %q", failure.Message)
			}
		})
	}
}

func TestReadAnswerLeObjetosEListas(t *testing.T) {
	item := core.OperationField{Type: core.FieldObject, Fields: []core.OperationField{{Name: "codigo", Type: core.FieldText}, {Name: "saldo", Type: core.FieldNumber}}}
	fields := []core.OperationField{
		{Name: "cliente", Type: core.FieldObject, Fields: []core.OperationField{{Name: "nome", Type: core.FieldText}}},
		{Name: "itens", Type: core.FieldList, Item: &item},
		{Name: "notas", Type: core.FieldList, Item: &core.OperationField{Type: core.FieldNumber}},
		{Name: "vazia", Type: core.FieldList, Item: &core.OperationField{Type: core.FieldText}},
		{Name: "ausente", Type: core.FieldObject, Fields: []core.OperationField{{Name: "x", Type: core.FieldText}}},
	}
	parts := []core.SOAPPart{
		stockPart("cliente", "Cliente"), stockPart("cliente.nome", "Nome"), stockPart("itens", "Item"), stockPart("itens.codigo", "Codigo"), stockPart("itens.saldo", "Saldo"),
		stockPart("notas", "Nota"), stockPart("vazia", "Vazia"), stockPart("ausente", "Ausente"), stockPart("ausente.x", "X"),
	}
	members := "<e:Cliente><e:Nome>Ana</e:Nome><e:Interno>1</e:Interno></e:Cliente><e:Item><e:Codigo>A</e:Codigo><e:Saldo>2</e:Saldo></e:Item><e:Nota>7</e:Nota><e:Item><e:Codigo>B</e:Codigo></e:Item><e:Nota>8.5</e:Nota>"

	got, err := answerWith(t, textXML, reserved(members), fields, parts)

	want := map[string]any{
		"cliente": map[string]any{"nome": "Ana"},
		"itens":   []any{map[string]any{"codigo": "A", "saldo": 2.0}, map[string]any{"codigo": "B"}},
		"notas":   []any{7.0, 8.5},
		"vazia":   []any{},
	}
	if err != nil || !reflect.DeepEqual(got, want) {
		t.Fatalf("readAnswer = %#v, %v", got, err)
	}
}

func TestReadAnswerRespeitaACodificacao(t *testing.T) {
	const latin, utf8Text = "caf\xe9", "café"
	declaring := func(encoding, value string) string {
		return `<?xml version="1.0" encoding="` + encoding + `"?>` + reserved("<e:Valor>"+value+"</e:Valor>")
	}
	cases := []struct{ name, contentType, content string }{
		{"só no documento", "text/xml", declaring("ISO-8859-1", latin)},
		{"só no cabeçalho", "text/xml; charset=ISO-8859-1", reserved("<e:Valor>" + latin + "</e:Valor>")},
		{"nos dois", "text/xml; charset=ISO-8859-1", declaring("iso-8859-1", latin)},
		{"cabeçalho UTF-8 vence o documento", textXML, declaring("ISO-8859-1", utf8Text)},
		{"cabeçalho ISO-8859-1 vence o documento", "text/xml; charset=iso-8859-1", declaring("UTF-8", latin)},
		{"nenhum", "text/xml", reserved("<e:Valor>" + utf8Text + "</e:Valor>")},
		{"cabeçalho ilegível", "text/xml; charset", declaring("UTF-8", utf8Text)},
		{"com a marca de UTF-8", textXML, "\uFEFF" + declaring("utf-8", utf8Text)},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			got, err := answerWith(t, tc.contentType, tc.content, []core.OperationField{{Name: "valor", Type: core.FieldText}}, []core.SOAPPart{stockPart("valor", "Valor")})

			if err != nil || got["valor"] != utf8Text {
				t.Fatalf("valor = %q, %v", got["valor"], err)
			}
		})
	}
}

func TestReadAnswerRecusaODocumentoQueNaoLe(t *testing.T) {
	good := reserved("<e:Valor>a</e:Valor>")
	nested := func(levels int) string {
		inside := levels - 3
		return reserved(strings.Repeat("<a>", inside) + strings.Repeat("</a>", inside))
	}
	cases := map[string]struct{ contentType, content string }{
		"DOCTYPE":                    {textXML, `<!DOCTYPE x [<!ENTITY a "b">]>` + good},
		"entidade externa":           {textXML, `<!DOCTYPE x SYSTEM "file:///etc/passwd">` + good},
		"entidade desconhecida":      {textXML, reserved("<e:Valor>&a;</e:Valor>")},
		"33 níveis":                  {textXML, nested(33)},
		"cortado":                    {textXML, good[:len(good)-5]},
		"dois documentos":            {textXML, good + good},
		"texto em volta":             {"multipart/related", "--parte\r\n\r\n" + good},
		"JSON":                       {"application/json", `{"valor":"a"}`},
		"envelope de outra versão":   {textXML, strings.ReplaceAll(good, envelope1, "urn:outro")},
		"envelope sem corpo":         {textXML, `<Envelope xmlns="` + envelope1 + `"/>`},
		"sem o elemento do contrato": {textXML, inEnvelope("<Outro/>")},
		"codificação do documento":   {"text/xml", `<?xml version="1.0" encoding="windows-1252"?>` + good},
		"codificação do cabeçalho":   {"text/xml; charset=utf-16", good},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := answerWith(t, tc.contentType, tc.content, []core.OperationField{{Name: "valor", Type: core.FieldText}}, []core.SOAPPart{stockPart("valor", "Valor")})

			requireCallError(t, err, core.CallUnanswered, outbound.CodeResponseInvalid)
		})
	}
	if body := soapBody([]byte(nested(32)), textXML); body == nil {
		t.Error("32 níveis foram recusados")
	}
}
