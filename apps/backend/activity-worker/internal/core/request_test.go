package core

import (
	"strings"
	"testing"
)

func TestCheckRequest(t *testing.T) {
	cases := []struct {
		name    string
		change  func(request *Request)
		problem string
	}{
		{name: "aceita o pedido completo", change: func(*Request) {}},
		{name: "recusa workspace vazio", change: func(r *Request) { r.WorkspaceID = " " }, problem: "workspaceId vazio"},
		{name: "recusa execução vazia", change: func(r *Request) { r.RunID = "" }, problem: "runId vazio"},
		{name: "recusa ativação vazia", change: func(r *Request) { r.ActivationID = "" }, problem: "activationId vazio"},
		{name: "recusa atividade sem nome", change: func(r *Request) { r.Activity.Name = "" }, problem: "activity.name vazio"},
		{name: "recusa versão menor que 1", change: func(r *Request) { r.Activity.Version = 0 }, problem: "activity.version 0"},
		{name: "recusa conexão sem id", change: func(r *Request) { r.Connection.ID = "" }, problem: "connection.id vazio"},
		{name: "recusa capacidade zero", change: func(r *Request) { r.Connection.Capacity = 0 }, problem: "connection.capacity 0"},
		{name: "recusa capacidade acima de 100", change: func(r *Request) { r.Connection.Capacity = 101 }, problem: "connection.capacity 101"},
		{name: "aceita ratePerMinute 600", change: func(r *Request) { r.Connection.RatePerMinute = 600 }},
		{name: "recusa ratePerMinute acima de 600", change: func(r *Request) { r.Connection.RatePerMinute = 601 }, problem: "connection.ratePerMinute 601"},
		{name: "recusa ratePerMinute negativo", change: func(r *Request) { r.Connection.RatePerMinute = -1 }, problem: "connection.ratePerMinute -1"},
		{name: "recusa chave de outra ativação", change: func(r *Request) { r.EffectKey = "ws/run/outra/1" }, problem: "fora do formato"},
		{name: "recusa chave com número zero", change: func(r *Request) { r.EffectKey = "ws/run/act/0" }, problem: "a partir de 1"},
		{name: "recusa chave sem número", change: func(r *Request) { r.EffectKey = "ws/run/act/x" }, problem: "a partir de 1"},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			request := validRequest()
			tc.change(&request)

			err := checkRequest(request)

			if tc.problem == "" {
				if err != nil {
					t.Fatalf("checkRequest: %v", err)
				}
				return
			}
			if err == nil || !strings.Contains(err.Error(), tc.problem) {
				t.Fatalf("checkRequest = %v, esperava %q", err, tc.problem)
			}
		})
	}
}
