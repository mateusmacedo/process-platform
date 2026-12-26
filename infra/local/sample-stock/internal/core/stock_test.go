package core

import (
	"errors"
	"testing"
)

func TestProductUsaODepositoPedidoOuOCentral(t *testing.T) {
	stock := NewStock()

	central, err := stock.Product(CodeAvailable, "")
	if err != nil || central.Warehouse != mainWarehouse {
		t.Fatalf("produto %+v, erro %v", central, err)
	}
	south, err := stock.Product(CodeAvailable, "sul")
	if err != nil || south.Warehouse != "sul" {
		t.Fatalf("produto %+v, erro %v", south, err)
	}
	if again, _ := stock.Product(CodeAvailable, ""); again.Warehouse != mainWarehouse {
		t.Fatalf("a consulta mudou o estoque: %+v", again)
	}
	if _, err := stock.Product("Z-00", ""); !errors.Is(err, ErrUnknownProduct) {
		t.Fatalf("erro %v, esperava produto desconhecido", err)
	}
}

func TestReserveDaOResultadoDeCadaProduto(t *testing.T) {
	cases := []struct {
		name     string
		code     string
		quantity int
		want     error
	}{
		{name: "existente", code: CodeAvailable, quantity: 2},
		{name: "sem estoque", code: CodeOutOfStock, quantity: 1, want: ErrOutOfStock},
		{name: "quantidade maior que o estoque", code: CodeOther, quantity: 6, want: ErrOutOfStock},
		{name: "desconhecido", code: "Z-00", quantity: 1, want: ErrUnknownProduct},
		{name: "quantidade inválida", code: CodeAvailable, quantity: 0, want: ErrInvalidQuantity},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if _, err := NewStock().Reserve(tc.code, tc.quantity, "chave"); !errors.Is(err, tc.want) {
				t.Fatalf("erro %v, esperava %v", err, tc.want)
			}
		})
	}
}

func TestReserveComAMesmaChaveDaAMesmaReserva(t *testing.T) {
	stock := NewStock()
	first, _ := stock.Reserve(CodeAvailable, 2, "chave-1")
	again, _ := stock.Reserve(CodeAvailable, 2, "chave-1")
	other, _ := stock.Reserve(CodeAvailable, 2, "chave-2")

	if first.ID == "" || first != again {
		t.Fatalf("a repetição deu outra reserva: %+v e %+v", first, again)
	}
	if first.ID == other.ID {
		t.Fatalf("chaves diferentes deram a mesma reserva %q", first.ID)
	}
}

func TestReserveDoProdutoInstavelRecusaEDepoisAceita(t *testing.T) {
	stock := NewStock()

	if _, err := stock.Reserve(CodeUnstable, 1, "chave"); !errors.Is(err, ErrUnavailable) {
		t.Fatalf("erro %v, esperava fora do ar", err)
	}
	if _, err := stock.Reserve(CodeUnstable, 1, "chave"); err != nil {
		t.Fatalf("o segundo pedido falhou: %v", err)
	}
}

func TestConfirmDoProdutoInstavelRecusaEDepoisAceita(t *testing.T) {
	stock := NewStock()
	order := Order{Items: []OrderItem{{Code: CodeAvailable, Quantity: 1}, {Code: CodeUnstable, Quantity: 1}}}

	if _, err := stock.Confirm(order, "chave"); !errors.Is(err, ErrUnavailable) {
		t.Fatalf("erro %v, esperava fora do ar", err)
	}
	if _, err := stock.Confirm(order, "chave"); err != nil {
		t.Fatalf("o segundo pedido falhou: %v", err)
	}
}

func TestConfirmSomaOsItensEGuardaOCliente(t *testing.T) {
	order := Order{
		Customer: Customer{Name: "Oficina Sul", Document: "123"},
		Items:    []OrderItem{{Code: CodeAvailable, Quantity: 2}, {Code: CodeOther, Quantity: 1}},
		Notes:    []string{"entregar de manhã"},
	}

	confirmed, err := NewStock().Confirm(order, "chave")
	if err != nil {
		t.Fatalf("Confirm: %v", err)
	}
	if confirmed.Customer != order.Customer || len(confirmed.Items) != 2 || len(confirmed.Notes) != 1 {
		t.Fatalf("pedido %+v", confirmed)
	}
	if confirmed.Total != 919.3 || confirmed.Items[1].Subtotal != 219.5 || confirmed.Items[0].Name != "Parafusadeira" {
		t.Fatalf("valores %+v", confirmed)
	}
}

func TestConfirmRecusaOPedidoInteiro(t *testing.T) {
	available := OrderItem{Code: CodeAvailable, Quantity: 1}
	cases := map[string]struct {
		items []OrderItem
		want  error
	}{
		"sem itens":           {want: ErrEmptyOrder},
		"item sem estoque":    {items: []OrderItem{available, {Code: CodeOutOfStock, Quantity: 1}}, want: ErrOutOfStock},
		"item desconhecido":   {items: []OrderItem{available, {Code: "Z-00", Quantity: 1}}, want: ErrUnknownProduct},
		"item sem quantidade": {items: []OrderItem{{Code: CodeAvailable}}, want: ErrInvalidQuantity},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			if _, err := NewStock().Confirm(Order{Items: tc.items}, "chave"); !errors.Is(err, tc.want) {
				t.Fatalf("erro %v, esperava %v", err, tc.want)
			}
		})
	}
}

func TestProductsDevolveUmaCopia(t *testing.T) {
	stock := NewStock()
	stock.Products()[0].Name = "outro"

	if products := stock.Products(); len(products) != 4 || products[0].Name != "Parafusadeira" {
		t.Fatalf("produtos %+v", products)
	}
}
