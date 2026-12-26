package main

import (
	"encoding/xml"
	"errors"
	"net/http"
	"strings"

	"infra/local/sample-stock/internal/core"
)

const (
	envelopeNamespace = "http://schemas.xmlsoap.org/soap/envelope/"
	stockNamespace    = "urn:process-platform:estoque"
	confirmAction     = stockNamespace + "/ConfirmarPedido"
	soapContentType   = "text/xml; charset=utf-8"

	faultClient = "soap:Client"
	faultServer = "soap:Server"
)

var (
	errUnknownAction   = errors.New("operação desconhecida")
	errUnreadableOrder = errors.New("o corpo não é o envelope esperado")
)

// orderEnvelope é o pedido do ConfirmarPedido. O elemento em outro espaço de
// nomes não é lido, e o pedido chega incompleto.
type orderEnvelope struct {
	XMLName xml.Name `xml:"http://schemas.xmlsoap.org/soap/envelope/ Envelope"`
	Body    struct {
		Order *soapOrder `xml:"urn:process-platform:estoque ConfirmarPedido"`
	} `xml:"http://schemas.xmlsoap.org/soap/envelope/ Body"`
}

type soapOrder struct {
	Customer struct {
		Name string `xml:"urn:process-platform:estoque Nome"`
	} `xml:"urn:process-platform:estoque Cliente"`
	Items []struct {
		Code     string `xml:"urn:process-platform:estoque Codigo"`
		Quantity int    `xml:"urn:process-platform:estoque Quantidade"`
	} `xml:"urn:process-platform:estoque Item"`
	Notes []string `xml:"urn:process-platform:estoque Observacao"`
}

// answerEnvelope é a resposta, com os prefixos escritos por extenso.
//
// WHY: a encoding/xml não escreve prefixo nem xmlns="", e o faultcode é um nome
// qualificado de um elemento sem espaço de nomes.
type answerEnvelope struct {
	XMLName       xml.Name   `xml:"soap:Envelope"`
	SoapNamespace string     `xml:"xmlns:soap,attr"`
	Namespace     string     `xml:"xmlns:est,attr"`
	Body          answerBody `xml:"soap:Body"`
}

type answerBody struct {
	Confirmed *soapConfirmed `xml:"est:PedidoConfirmado"`
	Fault     *soapFault     `xml:"soap:Fault"`
}

type soapConfirmed struct {
	Number   string              `xml:"est:Numero"`
	Customer string              `xml:"est:Cliente>est:Nome"`
	Items    []soapConfirmedItem `xml:"est:Item"`
	Notes    []string            `xml:"est:Observacao"`
	Total    float64             `xml:"est:Total"`
}

type soapConfirmedItem struct {
	Code     string  `xml:"est:Codigo"`
	Name     string  `xml:"est:Nome"`
	Quantity int     `xml:"est:Quantidade"`
	Subtotal float64 `xml:"est:Subtotal"`
}

type soapFault struct {
	Code   string       `xml:"faultcode"`
	Text   string       `xml:"faultstring"`
	Detail *faultDetail `xml:"detail"`
}

type faultDetail struct {
	OutOfStock string `xml:"est:ProdutoSemEstoque>est:Mensagem"`
}

// soapEndpoint atende o contrato wsdl/estoque.wsdl, em SOAP 1.1.
func soapEndpoint(stock *core.Stock) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		confirmed, err := confirmSOAP(stock, r)
		status, body := http.StatusOK, answerBody{Confirmed: confirmed}
		if err != nil {
			status, body = http.StatusInternalServerError, answerBody{Fault: faultOf(err)}
		}
		w.Header().Set("Content-Type", soapContentType)
		w.WriteHeader(status)
		complete(r, status, xml.NewEncoder(w).Encode(answerEnvelope{SoapNamespace: envelopeNamespace, Namespace: stockNamespace, Body: body}))
	}
}

func confirmSOAP(stock *core.Stock, r *http.Request) (*soapConfirmed, error) {
	if strings.Trim(r.Header.Get("SOAPAction"), `"`) != confirmAction {
		return nil, errUnknownAction
	}
	var envelope orderEnvelope
	if err := xml.NewDecoder(http.MaxBytesReader(nil, r.Body, maxBodyBytes)).Decode(&envelope); err != nil || envelope.Body.Order == nil {
		return nil, errUnreadableOrder
	}
	confirmed, err := stock.Confirm(envelope.Body.Order.order(), r.Header.Get(idempotencyHeader))
	if err != nil {
		return nil, err
	}
	return soapConfirmedOf(confirmed), nil
}

func (o soapOrder) order() core.Order {
	order := core.Order{Customer: core.Customer{Name: o.Customer.Name}, Notes: o.Notes}
	for _, item := range o.Items {
		order.Items = append(order.Items, core.OrderItem{Code: item.Code, Quantity: item.Quantity})
	}
	return order
}

func soapConfirmedOf(order core.ConfirmedOrder) *soapConfirmed {
	confirmed := &soapConfirmed{Number: order.Number, Customer: order.Customer.Name, Notes: order.Notes, Total: order.Total}
	for _, item := range order.Items {
		confirmed.Items = append(confirmed.Items, soapConfirmedItem(item))
	}
	return confirmed
}

// faultOf declara só a falta de estoque.
//
// NOTE: as outras recusas vão sem detalhe de propósito: são o Fault que a
// operação importada não declara, da mensagem (Client) ou do serviço (Server).
func faultOf(err error) *soapFault {
	fault := &soapFault{Code: faultClient, Text: err.Error()}
	if errors.Is(err, core.ErrOutOfStock) {
		fault.Detail = &faultDetail{OutOfStock: err.Error()}
	}
	if errors.Is(err, core.ErrUnavailable) {
		fault.Code = faultServer
	}
	return fault
}
