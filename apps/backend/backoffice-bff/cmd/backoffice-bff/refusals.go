package main

import (
	"context"
	"net/http"
	"strconv"
)

// NOTE: o nome e as propriedades são os da medida das APIs Java
// (`RequestRefusals`, em `packages/outbox`), para uma consulta só ler as duas.
const metricRequestRefusals = "RequestRefusals"

// refusal é um pedido respondido com erro: o `code` do corpo, o status e o
// modelo da rota, sem o valor do caminho nem a mensagem.
type refusal struct {
	code   string
	status int
	route  string
}

type refusalKey struct{}

// withRefusal devolve o pedido com o lugar onde a recusa dele é guardada.
//
// WHY: quem recusa (o corpo de erro do BFF ou o repasse) está dentro do router, e
// quem lê (a linha do pedido e a medida), fora. O pedido que já tem o lugar o
// mantém, para os dois lerem a mesma recusa.
func withRefusal(r *http.Request) (*http.Request, *refusal) {
	if tracked := refusalFrom(r.Context()); tracked != nil {
		return r, tracked
	}
	tracked := &refusal{}
	return r.WithContext(context.WithValue(r.Context(), refusalKey{}, tracked)), tracked
}

func refusalFrom(ctx context.Context) *refusal {
	tracked, _ := ctx.Value(refusalKey{}).(*refusal)
	return tracked
}

// recordRefusal guarda a recusa do pedido. A resposta sem código não é guardada,
// e a linha do pedido continua dizendo o status.
func recordRefusal(r *http.Request, status int, code string) {
	tracked := refusalFrom(r.Context())
	if tracked == nil || code == "" {
		return
	}
	*tracked = refusal{code: code, status: status, route: routeOf(r)}
}

// measureRefusals conta cada pedido respondido com um código de erro.
func measureRefusals(next http.Handler, metrics *metricsWriter) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		r, refused := withRefusal(r)
		next.ServeHTTP(w, r)
		if refused.code == "" {
			return
		}
		metrics.emit(nil, []metric{{name: metricRequestRefusals, unit: unitCount, value: 1}}, map[string]string{
			"code":   refused.code,
			"status": strconv.Itoa(refused.status),
			"route":  refused.route,
		})
	})
}
