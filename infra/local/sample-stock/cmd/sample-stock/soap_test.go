package main

import (
	"encoding/xml"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"testing"

	"infra/local/sample-stock/internal/core"
)

const wsdlPath = "../../wsdl/estoque.wsdl"

func orderLine(code, quantity string) string {
	return `<Item xmlns="urn:process-platform:estoque"><Codigo xmlns="urn:process-platform:estoque">` + code + `</Codigo><Quantidade xmlns="urn:process-platform:estoque">` + quantity + `</Quantidade></Item>`
}

// orderEnvelopeOf escreve o pedido como o conector do activity-worker o manda.
func orderEnvelopeOf(lines ...string) string {
	return `<?xml version="1.0" encoding="UTF-8"?>` +
		`<Envelope xmlns="http://schemas.xmlsoap.org/soap/envelope/"><Body xmlns="http://schemas.xmlsoap.org/soap/envelope/">` +
		`<ConfirmarPedido xmlns="urn:process-platform:estoque"><Cliente xmlns="urn:process-platform:estoque"><Nome xmlns="urn:process-platform:estoque">Oficina Sul &amp; Cia</Nome></Cliente>` +
		strings.Join(lines, "") +
		`<Observacao xmlns="urn:process-platform:estoque">entregar de manhã</Observacao></ConfirmarPedido></Body></Envelope>`
}

func call(router http.Handler, action, body string) *httptest.ResponseRecorder {
	request := httptest.NewRequest(http.MethodPost, "/soap", strings.NewReader(body))
	request.Header.Set("SOAPAction", `"`+action+`"`)
	request.Header.Set(idempotencyHeader, "chave-1")
	recorder := httptest.NewRecorder()
	router.ServeHTTP(recorder, request)
	return recorder
}

// contractNames são os elementos e as ações que o WSDL declara.
func contractNames(t *testing.T) map[string]bool {
	t.Helper()
	content, err := os.ReadFile(wsdlPath)
	if err != nil {
		t.Fatalf("ler o contrato: %v", err)
	}
	names := map[string]bool{}
	for _, element := range elementsOf(t, string(content)) {
		for _, attribute := range element.Attr {
			if attribute.Name.Local == "soapAction" || (element.Name.Local == "element" && attribute.Name.Local == "name") {
				names[attribute.Value] = true
			}
		}
	}
	return names
}

func elementsOf(t *testing.T, document string) []xml.StartElement {
	t.Helper()
	decoder := xml.NewDecoder(strings.NewReader(document))
	var elements []xml.StartElement
	for {
		token, err := decoder.Token()
		if errors.Is(err, io.EOF) {
			return elements
		}
		if err != nil {
			t.Fatalf("documento ilegível: %v", err)
		}
		if start, ok := token.(xml.StartElement); ok {
			elements = append(elements, start.Copy())
		}
	}
}

func requireAnswer(t *testing.T, response *httptest.ResponseRecorder, status int, body string) {
	t.Helper()
	want := `<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/" xmlns:est="urn:process-platform:estoque"><soap:Body>` + body + `</soap:Body></soap:Envelope>`
	if response.Code != status || response.Header().Get("Content-Type") != soapContentType || response.Body.String() != want {
		t.Fatalf("resposta %d %s\n%s\nesperava %d\n%s", response.Code, response.Header().Get("Content-Type"), response.Body, status, want)
	}
	names := contractNames(t)
	for _, element := range elementsOf(t, want) {
		if element.Name.Space == stockNamespace && !names[element.Name.Local] {
			t.Errorf("o contrato não declara o elemento %s", element.Name.Local)
		}
	}
}

func TestSOAPConfirmaOPedidoComObjetoELista(t *testing.T) {
	number := func(order core.Order) string {
		confirmed, err := core.NewStock().Confirm(order, "chave-1")
		if err != nil {
			t.Fatalf("Confirm: %v", err)
		}
		return confirmed.Number
	}(core.Order{
		Customer: core.Customer{Name: "Oficina Sul & Cia"},
		Items:    []core.OrderItem{{Code: core.CodeAvailable, Quantity: 2}, {Code: core.CodeOther, Quantity: 1}},
		Notes:    []string{"entregar de manhã"},
	})

	response := call(newRouter(core.NewStock()), confirmAction, orderEnvelopeOf(orderLine("A-10", "2"), orderLine("B-20", "1")))

	requireAnswer(t, response, http.StatusOK, `<est:PedidoConfirmado><est:Numero>`+number+`</est:Numero><est:Cliente><est:Nome>Oficina Sul &amp; Cia</est:Nome></est:Cliente>`+
		`<est:Item><est:Codigo>A-10</est:Codigo><est:Nome>Parafusadeira</est:Nome><est:Quantidade>2</est:Quantidade><est:Subtotal>699.8</est:Subtotal></est:Item>`+
		`<est:Item><est:Codigo>B-20</est:Codigo><est:Nome>Furadeira</est:Nome><est:Quantidade>1</est:Quantidade><est:Subtotal>219.5</est:Subtotal></est:Item>`+
		`<est:Observacao>entregar de manhã</est:Observacao><est:Total>919.3</est:Total></est:PedidoConfirmado>`)
}

func TestSOAPRespondeUmFaultPorRecusa(t *testing.T) {
	cases := map[string]struct{ action, body, fault string }{
		"sem estoque, declarado": {confirmAction, orderEnvelopeOf(orderLine("C-30", "1")),
			`<faultcode>soap:Client</faultcode><faultstring>produto sem estoque</faultstring><detail><est:ProdutoSemEstoque><est:Mensagem>produto sem estoque</est:Mensagem></est:ProdutoSemEstoque></detail>`},
		"desconhecido, da mensagem": {confirmAction, orderEnvelopeOf(orderLine("Z-00", "1")),
			`<faultcode>soap:Client</faultcode><faultstring>produto desconhecido</faultstring>`},
		"instável, do serviço": {confirmAction, orderEnvelopeOf(orderLine("X-90", "1")),
			`<faultcode>soap:Server</faultcode><faultstring>estoque fora do ar</faultstring>`},
		"outra ação": {stockNamespace + "/Outra", orderEnvelopeOf(orderLine("A-10", "1")),
			`<faultcode>soap:Client</faultcode><faultstring>operação desconhecida</faultstring>`},
		"item em outro espaço de nomes": {confirmAction, orderEnvelopeOf(`<Item xmlns="urn:outro"/>`),
			`<faultcode>soap:Client</faultcode><faultstring>pedido sem itens</faultstring>`},
		"quantidade que não é número": {confirmAction, orderEnvelopeOf(orderLine("A-10", "dois")),
			`<faultcode>soap:Client</faultcode><faultstring>o corpo não é o envelope esperado</faultstring>`},
		"corpo sem envelope": {confirmAction, `{}`,
			`<faultcode>soap:Client</faultcode><faultstring>o corpo não é o envelope esperado</faultstring>`},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			response := call(newRouter(core.NewStock()), tc.action, tc.body)

			requireAnswer(t, response, http.StatusInternalServerError, `<soap:Fault>`+tc.fault+`</soap:Fault>`)
		})
	}
}

func TestSOAPAceitaOPedidoInstavelNaSegundaVez(t *testing.T) {
	router := newRouter(core.NewStock())
	order := orderEnvelopeOf(orderLine("X-90", "1"))

	if first, second := call(router, confirmAction, order), call(router, confirmAction, order); first.Code != 500 || second.Code != 200 {
		t.Fatalf("estados %d e %d", first.Code, second.Code)
	}
}

func TestSOAPAtendeAAcaoDoContrato(t *testing.T) {
	if !contractNames(t)[confirmAction] {
		t.Fatalf("o contrato não declara a ação %s", confirmAction)
	}
}
