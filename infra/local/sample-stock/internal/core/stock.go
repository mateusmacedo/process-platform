// Package core tem as regras do estoque de exemplo: poucos produtos fixos, cada
// um com um resultado previsível.
package core

import (
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"slices"
	"sync/atomic"
)

// Códigos dos produtos, pelo resultado que cada um dá.
const (
	CodeAvailable  = "A-10"
	CodeOther      = "B-20"
	CodeOutOfStock = "C-30"
	CodeUnstable   = "X-90"
)

// Recusas do estoque.
var (
	ErrUnknownProduct  = errors.New("produto desconhecido")
	ErrOutOfStock      = errors.New("produto sem estoque")
	ErrUnavailable     = errors.New("estoque fora do ar")
	ErrInvalidQuantity = errors.New("quantidade menor que 1")
	ErrEmptyOrder      = errors.New("pedido sem itens")
)

const (
	conditionNew  = "novo"
	conditionUsed = "usado"
	mainWarehouse = "central"
	identitySize  = 4
)

// Product é um produto do estoque.
type Product struct {
	Code        string  `json:"codigo"`
	Name        string  `json:"nome"`
	Price       float64 `json:"preco"`
	Available   int     `json:"disponivel"`
	Condition   string  `json:"situacao"`
	RestockedOn string  `json:"reposicao"`
	OnSale      bool    `json:"promocao"`
	Warehouse   string  `json:"deposito"`
}

// Reservation é a reserva de um produto.
type Reservation struct {
	ID       string `json:"reservationId"`
	Code     string `json:"codigo"`
	Quantity int    `json:"quantidade"`
}

// Customer é quem faz o pedido.
type Customer struct {
	Name     string `json:"nome"`
	Document string `json:"documento,omitempty"`
}

// OrderItem é uma linha do pedido.
type OrderItem struct {
	Code     string `json:"codigo"`
	Quantity int    `json:"quantidade"`
}

// Order é o pedido como o cliente o manda.
type Order struct {
	Customer Customer    `json:"cliente"`
	Items    []OrderItem `json:"itens"`
	Notes    []string    `json:"observacoes,omitempty"`
}

// ConfirmedItem é uma linha do pedido aceito, com o preço dela.
type ConfirmedItem struct {
	Code     string  `json:"codigo"`
	Name     string  `json:"nome"`
	Quantity int     `json:"quantidade"`
	Subtotal float64 `json:"subtotal"`
}

// ConfirmedOrder é o pedido aceito.
type ConfirmedOrder struct {
	Number   string          `json:"numero"`
	Customer Customer        `json:"cliente"`
	Items    []ConfirmedItem `json:"itens"`
	Notes    []string        `json:"observacoes"`
	Total    float64         `json:"total"`
}

// Stock é o estoque de exemplo. O estoque não baixa: a mesma chamada dá sempre
// o mesmo resultado, menos a do produto instável.
type Stock struct {
	products []Product
	unstable atomic.Int64
}

// NewStock cria o estoque com os produtos fixos.
func NewStock() *Stock {
	return &Stock{products: []Product{
		{Code: CodeAvailable, Name: "Parafusadeira", Price: 349.9, Available: 20, Condition: conditionNew, RestockedOn: "2026-12-01", OnSale: true, Warehouse: mainWarehouse},
		{Code: CodeOther, Name: "Furadeira", Price: 219.5, Available: 5, Condition: conditionUsed, RestockedOn: "2026-11-15", Warehouse: mainWarehouse},
		{Code: CodeOutOfStock, Name: "Serra circular", Price: 589, Condition: conditionNew, RestockedOn: "2026-10-03", Warehouse: mainWarehouse},
		{Code: CodeUnstable, Name: "Lixadeira", Price: 189, Available: 9, Condition: conditionNew, RestockedOn: "2026-12-20", Warehouse: mainWarehouse},
	}}
}

// Products devolve todos os produtos, na ordem do estoque.
func (s *Stock) Products() []Product {
	return slices.Clone(s.products)
}

// Product devolve o produto no depósito pedido; sem depósito, vale o central.
func (s *Stock) Product(code, warehouse string) (Product, error) {
	for _, product := range s.products {
		if product.Code != code {
			continue
		}
		if warehouse != "" {
			product.Warehouse = warehouse
		}
		return product, nil
	}
	return Product{}, ErrUnknownProduct
}

// Reserve reserva o produto. A mesma chave dá sempre a mesma reserva. O produto
// instável recusa um pedido e aceita o seguinte.
func (s *Stock) Reserve(code string, quantity int, key string) (Reservation, error) {
	if err := s.check(OrderItem{Code: code, Quantity: quantity}); err != nil {
		return Reservation{}, err
	}
	if s.failsNow(code) {
		return Reservation{}, ErrUnavailable
	}
	return Reservation{ID: "R-" + identity(key, code, quantity), Code: code, Quantity: quantity}, nil
}

// failsNow diz se o produto instável recusa esta chamada.
func (s *Stock) failsNow(code string) bool {
	return code == CodeUnstable && s.unstable.Add(1)%2 == 1
}

// Confirm aceita o pedido inteiro ou nenhuma linha dele. O pedido com o produto
// instável é recusado uma vez e aceito na seguinte.
func (s *Stock) Confirm(order Order, key string) (ConfirmedOrder, error) {
	if len(order.Items) == 0 {
		return ConfirmedOrder{}, ErrEmptyOrder
	}
	confirmed := ConfirmedOrder{
		Number:   "P-" + identity(key, order),
		Customer: order.Customer,
		Items:    make([]ConfirmedItem, 0, len(order.Items)),
		Notes:    append([]string{}, order.Notes...),
	}
	for _, item := range order.Items {
		if err := s.check(item); err != nil {
			return ConfirmedOrder{}, err
		}
		product, err := s.Product(item.Code, "")
		if err != nil {
			return ConfirmedOrder{}, err
		}
		subtotal := product.Price * float64(item.Quantity)
		confirmed.Items = append(confirmed.Items, ConfirmedItem{Code: item.Code, Name: product.Name, Quantity: item.Quantity, Subtotal: subtotal})
		confirmed.Total += subtotal
	}
	if slices.ContainsFunc(order.Items, func(item OrderItem) bool { return s.failsNow(item.Code) }) {
		return ConfirmedOrder{}, ErrUnavailable
	}
	return confirmed, nil
}

func (s *Stock) check(item OrderItem) error {
	if item.Quantity < 1 {
		return ErrInvalidQuantity
	}
	product, err := s.Product(item.Code, "")
	if err != nil {
		return err
	}
	if product.Available < item.Quantity {
		return ErrOutOfStock
	}
	return nil
}

// identity tira um identificador curto da chave e do conteúdo do pedido, para a
// repetição devolver o mesmo.
func identity(key string, content ...any) string {
	sum := sha256.Sum256(fmt.Appendf(nil, "%q %+v", key, content))
	return hex.EncodeToString(sum[:identitySize])
}
