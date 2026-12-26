package main

import (
	"encoding/json"
	"errors"
	"log/slog"
	"net/http"
	"strconv"
	"strings"

	"infra/local/sample-stock/internal/core"
)

const (
	idempotencyHeader = "Idempotency-Key"
	maxBodyBytes      = 64 * 1024

	defaultLargeKiB = 1100
	maxLargeKiB     = 4096
)

// reply é a resposta de uma rota: o estado e o corpo em JSON.
type reply struct {
	status int
	body   any
}

type failure struct {
	Message string `json:"mensagem"`
}

type reservationRequest struct {
	Quantity int `json:"quantidade"`
}

type largeContent struct {
	Content string `json:"conteudo"`
}

func newRouter(stock *core.Stock) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /produtos", answer(func(*http.Request) reply {
		return reply{http.StatusOK, stock.Products()}
	}))
	mux.HandleFunc("GET /produtos/{codigo}", answer(func(r *http.Request) reply {
		product, err := stock.Product(r.PathValue("codigo"), r.URL.Query().Get("warehouse-id"))
		return resultOf(http.StatusOK, product, err)
	}))
	mux.HandleFunc("POST /produtos/{codigo}/reservas", answer(func(r *http.Request) reply {
		var body reservationRequest
		if err := decode(r, &body); err != nil {
			return unreadable()
		}
		reservation, err := stock.Reserve(r.PathValue("codigo"), body.Quantity, r.Header.Get(idempotencyHeader))
		return resultOf(http.StatusCreated, reservation, err)
	}))
	mux.HandleFunc("POST /pedidos", answer(func(r *http.Request) reply {
		var order core.Order
		if err := decode(r, &order); err != nil {
			return unreadable()
		}
		confirmed, err := stock.Confirm(order, r.Header.Get(idempotencyHeader))
		return resultOf(http.StatusCreated, confirmed, err)
	}))
	mux.HandleFunc("GET /grande", answer(large))
	mux.HandleFunc("POST /soap", soapEndpoint(stock))
	return mux
}

// answer escreve a resposta da rota e a linha-resumo dela.
func answer(route func(*http.Request) reply) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		result := route(r)
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(result.status)
		complete(r, result.status, json.NewEncoder(w).Encode(result.body))
	}
}

func complete(r *http.Request, status int, writeError error) {
	if writeError != nil {
		slog.WarnContext(r.Context(), "response_write_failed", "route", r.Pattern, "error", writeError.Error())
	}
	slog.InfoContext(r.Context(), "request_completed", "route", r.Pattern, "status", status)
}

func decode(r *http.Request, target any) error {
	return json.NewDecoder(http.MaxBytesReader(nil, r.Body, maxBodyBytes)).Decode(target)
}

func unreadable() reply {
	return reply{http.StatusBadRequest, failure{"o corpo não é o JSON esperado"}}
}

func resultOf(status int, body any, err error) reply {
	if err != nil {
		return reply{statusOf(err), failure{err.Error()}}
	}
	return reply{status, body}
}

// statusOf liga cada recusa do estoque a um estado.
//
// NOTE: o 400 fica fora do contrato (openapi.json) de propósito: é a recusa que
// a operação importada não declara.
func statusOf(err error) int {
	switch {
	case errors.Is(err, core.ErrUnknownProduct):
		return http.StatusNotFound
	case errors.Is(err, core.ErrOutOfStock):
		return http.StatusConflict
	case errors.Is(err, core.ErrUnavailable):
		return http.StatusServiceUnavailable
	default:
		return http.StatusBadRequest
	}
}

// large devolve um texto do tamanho pedido em KiB; o padrão passa do limite da
// resposta que o worker lê.
func large(r *http.Request) reply {
	size := defaultLargeKiB
	if written := r.URL.Query().Get("kib"); written != "" {
		asked, err := strconv.Atoi(written)
		if err != nil || asked < 1 || asked > maxLargeKiB {
			return reply{http.StatusBadRequest, failure{"kib vai de 1 a 4096"}}
		}
		size = asked
	}
	return reply{http.StatusOK, largeContent{strings.Repeat("a", size*1024)}}
}
