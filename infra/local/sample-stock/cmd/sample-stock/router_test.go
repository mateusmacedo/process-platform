package main

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/aws/aws-lambda-go/events"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"infra/local/sample-stock/internal/core"
)

const orderBody = `{"cliente":{"nome":"Oficina Sul"},"itens":[{"codigo":"A-10","quantidade":2},{"codigo":"B-20","quantidade":1}],"observacoes":["entregar de manhã"]}`

func send(router http.Handler, method, target, body string) *httptest.ResponseRecorder {
	recorder := httptest.NewRecorder()
	router.ServeHTTP(recorder, httptest.NewRequest(method, target, strings.NewReader(body)))
	return recorder
}

func TestRotasRespondemConformeOContrato(t *testing.T) {
	contract := readContract(t)
	cases := []struct {
		name   string
		method string
		path   string
		target string
		body   string
		status int
	}{
		{name: "lista", method: "get", path: "/produtos", target: "/produtos", status: 200},
		{name: "produto", method: "get", path: "/produtos/{codigo}", target: "/produtos/A-10?warehouse-id=sul", status: 200},
		{name: "produto desconhecido", method: "get", path: "/produtos/{codigo}", target: "/produtos/Z-00", status: 404},
		{name: "reserva", method: "post", path: "/produtos/{codigo}/reservas", target: "/produtos/A-10/reservas", body: `{"quantidade":2}`, status: 201},
		{name: "reserva de desconhecido", method: "post", path: "/produtos/{codigo}/reservas", target: "/produtos/Z-00/reservas", body: `{"quantidade":2}`, status: 404},
		{name: "reserva sem estoque", method: "post", path: "/produtos/{codigo}/reservas", target: "/produtos/C-30/reservas", body: `{"quantidade":2}`, status: 409},
		{name: "pedido", method: "post", path: "/pedidos", target: "/pedidos", body: orderBody, status: 201},
		{name: "pedido sem estoque", method: "post", path: "/pedidos", target: "/pedidos", body: `{"itens":[{"codigo":"C-30","quantidade":1}]}`, status: 409},
		{name: "pedido de desconhecido", method: "post", path: "/pedidos", target: "/pedidos", body: `{"itens":[{"codigo":"Z-00","quantidade":1}]}`, status: 404},
		{name: "texto grande", method: "get", path: "/grande", target: "/grande", status: 200},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			response := send(newRouter(core.NewStock()), strings.ToUpper(tc.method), tc.target, tc.body)
			if response.Code != tc.status {
				t.Fatalf("estado %d, esperava %d: %s", response.Code, tc.status, response.Body)
			}
			contract.requireResponse(t, tc.path, tc.method, tc.status, response.Body.Bytes())
		})
	}
}

func TestRotasRecusamForaDoContrato(t *testing.T) {
	cases := map[string]struct{ method, target, body string }{
		"corpo da reserva fora do JSON": {http.MethodPost, "/produtos/A-10/reservas", "quantidade=2"},
		"quantidade inválida":           {http.MethodPost, "/produtos/A-10/reservas", `{"quantidade":0}`},
		"corpo do pedido fora do JSON":  {http.MethodPost, "/pedidos", "{"},
		"pedido sem itens":              {http.MethodPost, "/pedidos", "{}"},
		"tamanho fora do limite":        {http.MethodGet, "/grande?kib=5000", ""},
		"tamanho que não é número":      {http.MethodGet, "/grande?kib=muito", ""},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			if response := send(newRouter(core.NewStock()), tc.method, tc.target, tc.body); response.Code != http.StatusBadRequest {
				t.Fatalf("estado %d, esperava 400: %s", response.Code, response.Body)
			}
		})
	}
}

func TestReservaDoProdutoInstavelFalhaEDepoisPassa(t *testing.T) {
	router := newRouter(core.NewStock())

	first := send(router, http.MethodPost, "/produtos/X-90/reservas", `{"quantidade":1}`)
	second := send(router, http.MethodPost, "/produtos/X-90/reservas", `{"quantidade":1}`)

	if first.Code != http.StatusServiceUnavailable || second.Code != http.StatusCreated {
		t.Fatalf("estados %d e %d, esperava 503 e 201", first.Code, second.Code)
	}
}

func TestPedidoDoProdutoInstavelFalhaEDepoisPassa(t *testing.T) {
	const body = `{"itens":[{"codigo":"X-90","quantidade":1}]}`
	router := newRouter(core.NewStock())

	if first, second := send(router, http.MethodPost, "/pedidos", body), send(router, http.MethodPost, "/pedidos", body); first.Code != http.StatusServiceUnavailable || second.Code != http.StatusCreated {
		t.Fatalf("estados %d e %d", first.Code, second.Code)
	}
}

func TestTextoGrandeTemOTamanhoPedido(t *testing.T) {
	const mebibyte = 1024 * 1024
	router := newRouter(core.NewStock())

	if size := send(router, http.MethodGet, "/grande", "").Body.Len(); size <= mebibyte {
		t.Fatalf("o padrão tem %d bytes, esperava mais de 1 MiB", size)
	}
	if size := send(router, http.MethodGet, "/grande?kib=80", "").Body.Len(); size <= 80*1024 || size >= mebibyte {
		t.Fatalf("a resposta de 80 KiB tem %d bytes", size)
	}
}

func TestRotaRespondeNaLambdaComAChaveDoPedido(t *testing.T) {
	reserve := func(key string) core.Reservation {
		event := events.APIGatewayV2HTTPRequest{
			RawPath: "/produtos/A-10/reservas",
			Headers: map[string]string{"idempotency-key": key},
			Body:    `{"quantidade":2}`,
			RequestContext: events.APIGatewayV2HTTPRequestContext{
				HTTP: events.APIGatewayV2HTTPRequestContextHTTPDescription{Method: http.MethodPost, Path: "/produtos/A-10/reservas"},
			},
		}
		response, err := httpadapter.NewV2(newRouter(core.NewStock())).ProxyWithContext(context.Background(), event)
		if err != nil || response.StatusCode != http.StatusCreated {
			t.Fatalf("estado %d, erro %v", response.StatusCode, err)
		}
		var reservation core.Reservation
		if err := json.Unmarshal([]byte(response.Body), &reservation); err != nil {
			t.Fatalf("corpo: %v", err)
		}
		return reservation
	}

	if first, again, other := reserve("chave-1"), reserve("chave-1"), reserve("chave-2"); first != again || first.ID == other.ID {
		t.Fatalf("reservas %+v, %+v e %+v", first, again, other)
	}
}
