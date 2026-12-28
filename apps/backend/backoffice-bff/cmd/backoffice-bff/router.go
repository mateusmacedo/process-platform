package main

import (
	"log/slog"
	"net/http"
	"runtime/debug"
	"time"

	"go.opentelemetry.io/contrib/instrumentation/net/http/otelhttp"
)

// routeGroup registra as rotas de um prefixo do BFF: o repasse a um serviço de
// domínio ou o canal de tempo real.
type routeGroup interface {
	register(mux *http.ServeMux)
	pathPrefix() string
}

const healthPath = "/health"

// WHY: o painel e os workers também respondem em /health, na mesma porta. O
// balanceador pede o caminho com o nome do serviço, e o endereço de uma tarefa
// que passou a ser de outro deixa de contar como BFF.
const ownHealthPath = healthPath + "/" + serviceName

func isHealthCheck(r *http.Request) bool {
	return r.URL.Path == healthPath || r.URL.Path == ownHealthPath
}

func newRouter(auth authHandlers, protection *http.CrossOriginProtection, groups ...routeGroup) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET "+healthPath, health)
	mux.HandleFunc("GET "+ownHealthPath, health)
	mux.HandleFunc("GET /auth/session", withoutCaching(auth.session))
	mux.HandleFunc("POST /auth/logout", withoutCaching(auth.logout))
	registered := map[string]bool{}
	for _, routes := range groups {
		routes.register(mux)
		prefix := routes.pathPrefix()
		if !registered[prefix] {
			mux.HandleFunc(prefix+"/", withoutCaching(routeNotFound))
			registered[prefix] = true
		}
	}
	return assignRequestID(logRequest(recoverPanic(protection.Handler(otelhttp.RouteMiddleware(mux)))))
}

// WHY: a rota fora da lista de um repasse é decisão do BFF, e não do serviço;
// o painel a recebe no mesmo corpo de erro dos outros erros do BFF, e não no
// texto do ServeMux. Vale também para o método que a lista não tem.
func routeNotFound(w http.ResponseWriter, r *http.Request) {
	writeError(w, r, http.StatusNotFound, "not_found", "Rota não encontrada")
}

// statusRecorder guarda o status que o handler escreveu, para o resumo da
// requisição.
type statusRecorder struct {
	http.ResponseWriter
	status int
}

func (s *statusRecorder) WriteHeader(status int) {
	s.status = status
	s.ResponseWriter.WriteHeader(status)
}

// Unwrap deixa o http.ResponseController alcançar o ResponseWriter original.
func (s *statusRecorder) Unwrap() http.ResponseWriter { return s.ResponseWriter }

// logRequest emite a linha-resumo de cada requisição, inclusive a que termina
// em 500 depois do recoverPanic. A do pedido recusado leva o `code` do corpo de
// erro, que diz qual regra o recusou.
//
// WHY: o health check do ALB chega a cada poucos segundos; vai para DEBUG para
// não afogar o log de quem investiga um incidente.
func logRequest(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		startedAt := time.Now()
		recorder := &statusRecorder{ResponseWriter: w, status: http.StatusOK}
		r, refused := withRefusal(r)
		defer func() {
			level := slog.LevelInfo
			if isHealthCheck(r) {
				level = slog.LevelDebug
			}
			summary := []any{
				"method", r.Method, "route", routeOf(r),
				"status", recorder.status, "durationMs", time.Since(startedAt).Milliseconds(),
			}
			if refused.code != "" {
				summary = append(summary, "code", refused.code)
			}
			slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)
		}()
		next.ServeHTTP(recorder, r)
	})
}

// NOTE: os identificadores do caminho que ligam a linha do pedido aos logs dos
// serviços de domínio; o ServeMux os preenche no mesmo *http.Request ao casar
// a rota.
var correlationPathValues = []string{"workspaceId", "cardId", "runId"}

// WHY: o valor vem do cliente; o teto impede que um id forjado infle a linha.
const maxCorrelationValueLength = 128

// correlationOf devolve os identificadores da rota que atendeu o pedido, os
// que existem e cabem no teto.
func correlationOf(r *http.Request) []any {
	var attrs []any
	for _, name := range correlationPathValues {
		value := r.PathValue(name)
		if value != "" && len(value) <= maxCorrelationValueLength {
			attrs = append(attrs, name, value)
		}
	}
	return attrs
}

// recoverPanic transforma um panic no handler em log e resposta 500 genérica.
//
// WHY: na Lambda, o httpadapter roda o handler na própria goroutine do
// runtime, e um panic sem recover derruba a invocação; em container, o
// net/http só fecha a conexão, sem resposta. O detalhe fica no log, nunca na
// resposta; o requestId é o elo entre os dois.
func recoverPanic(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		defer func() {
			recovered := recover()
			if recovered == nil {
				return
			}
			if isSilentAbort(recovered) {
				panic(recovered)
			}
			slog.ErrorContext(r.Context(), "handler_panic",
				"method", r.Method, "path", r.URL.Path,
				"error", recovered, "stack", string(debug.Stack()))
			writeError(w, r, http.StatusInternalServerError, "internal", "Erro interno")
		}()
		next.ServeHTTP(w, r)
	})
}

// NOTE: http.ErrAbortHandler é o jeito documentado de abortar a resposta em
// silêncio; quem o usa quer que ele chegue ao servidor.
func isSilentAbort(recovered any) bool {
	return recovered == http.ErrAbortHandler
}
