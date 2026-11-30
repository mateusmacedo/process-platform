package access

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"reflect"
	"sort"
	"strings"
	"sync"
	"testing"
	"time"

	"apps/services/backoffice-bff/internal/core"
)

type recordedCall struct {
	path          string
	authorization string
}

type stubbedAnswer struct {
	status int
	body   string
}

// NOTE: as duas chamadas do cliente chegam juntas, então o registro tem trava
// e a leitura devolve as chamadas em ordem de caminho.
type callLog struct {
	mu    sync.Mutex
	calls []recordedCall
}

func (l *callLog) record(call recordedCall) {
	l.mu.Lock()
	defer l.mu.Unlock()
	l.calls = append(l.calls, call)
}

func (l *callLog) sorted() []recordedCall {
	l.mu.Lock()
	defer l.mu.Unlock()
	calls := append([]recordedCall{}, l.calls...)
	sort.Slice(calls, func(i, j int) bool { return calls[i].path < calls[j].path })
	return calls
}

func accessStub(t *testing.T, answers map[string]stubbedAnswer) (*httptest.Server, *callLog) {
	t.Helper()
	log := &callLog{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		log.record(recordedCall{path: r.URL.Path, authorization: r.Header.Get("Authorization")})
		answer, known := answers[r.URL.Path]
		if !known {
			w.WriteHeader(http.StatusNotFound)
			return
		}
		w.Header().Set("content-type", "application/json")
		w.WriteHeader(answer.status)
		_, _ = w.Write([]byte(answer.body))
	}))
	t.Cleanup(server.Close)
	return server, log
}

const meBody = `{"id":"p-1","name":"Ana","email":"ana@example.com","platformAdmin":true,"workspaces":[]}`

const workspacesBody = `[{"id":"w-1","name":"Jurídico","permissions":["boards:read","tasks:read"]}]`

var (
	meOK         = stubbedAnswer{http.StatusOK, meBody}
	workspacesOK = stubbedAnswer{http.StatusOK, workspacesBody}
)

func answersWith(me, workspaces stubbedAnswer) map[string]stubbedAnswer {
	return map[string]stubbedAnswer{mePath: me, workspacesPath: workspaces}
}

func TestOfJuntaQuemAdministraComOsWorkspacesQueAPessoaPodeUsar(t *testing.T) {
	server, log := accessStub(t, answersWith(meOK, workspacesOK))

	authorization, err := NewClient(server.URL+"/", server.Client()).Of(context.Background(), "token-da-ana")

	want := core.Authorization{
		PlatformAdmin: true,
		Workspaces: []core.WorkspaceAccess{
			{ID: "w-1", Name: "Jurídico", Permissions: []string{"boards:read", "tasks:read"}},
		},
	}
	if err != nil || !reflect.DeepEqual(authorization, want) {
		t.Fatalf("autorização inesperada: %+v, erro %v", authorization, err)
	}
	wantCalls := []recordedCall{
		{path: "/me", authorization: "Bearer token-da-ana"},
		{path: "/workspaces", authorization: "Bearer token-da-ana"},
	}
	if calls := log.sorted(); !reflect.DeepEqual(calls, wantCalls) {
		t.Fatalf("chamadas esperadas %+v, feitas %+v", wantCalls, calls)
	}
}

func TestOfSemWorkspacesDevolveAListaVazia(t *testing.T) {
	server, _ := accessStub(t, answersWith(meOK, stubbedAnswer{http.StatusOK, `[]`}))

	authorization, err := NewClient(server.URL, server.Client()).Of(context.Background(), "token")

	if err != nil || authorization.Workspaces == nil || len(authorization.Workspaces) != 0 {
		t.Fatalf("esperava a lista vazia, recebido %+v, erro %v", authorization, err)
	}
}

func TestOfSemAccessTokenNaoChamaAAPI(t *testing.T) {
	server, log := accessStub(t, answersWith(meOK, workspacesOK))

	_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "")

	if calls := log.sorted(); !errors.Is(err, core.ErrUnauthenticated) || len(calls) != 0 {
		t.Fatalf("esperava sessão não autenticada sem chamada: erro %v, chamadas %d", err, len(calls))
	}
}

func TestOfTrataARecusaDoTokenComoSessaoNaoAutenticada(t *testing.T) {
	refused := stubbedAnswer{http.StatusUnauthorized, ""}
	cases := map[string]map[string]stubbedAnswer{
		"nas duas chamadas": answersWith(refused, refused),
		"só em /me":         answersWith(refused, workspacesOK),
		"só em /workspaces": answersWith(meOK, refused),
	}
	for name, answers := range cases {
		t.Run(name, func(t *testing.T) {
			server, _ := accessStub(t, answers)

			_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "vencido")

			if !errors.Is(err, core.ErrUnauthenticated) {
				t.Fatalf("esperava sessão não autenticada, recebido %v", err)
			}
		})
	}
}

func TestOfFalhaSemConfundirComSessaoExpirada(t *testing.T) {
	cases := map[string]struct {
		answers map[string]stubbedAnswer
		want    string
	}{
		"erro interno em /me": {
			answersWith(stubbedAnswer{http.StatusInternalServerError, `{"error":{"code":"internal"}}`}, workspacesOK),
			"o access respondeu 500 em /me",
		},
		"erro interno em /workspaces": {
			answersWith(meOK, stubbedAnswer{http.StatusInternalServerError, `{"error":{"code":"internal"}}`}),
			"o access respondeu 500 em /workspaces",
		},
		"resposta de /me que não é JSON": {
			answersWith(stubbedAnswer{http.StatusOK, "<html>"}, workspacesOK),
			"ler a resposta do access",
		},
		"resposta de /workspaces que não é JSON": {
			answersWith(meOK, stubbedAnswer{http.StatusOK, "<html>"}),
			"ler a resposta do access",
		},
		"recusa por outra condição": {
			answersWith(stubbedAnswer{http.StatusForbidden, ""}, workspacesOK),
			"o access respondeu 403 em /me",
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			server, _ := accessStub(t, test.answers)

			_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "token")

			if err == nil || errors.Is(err, core.ErrUnauthenticated) || !strings.Contains(err.Error(), test.want) {
				t.Fatalf("esperava a falha %q, recebido %v", test.want, err)
			}
		})
	}
}

func TestOfFalhaQuandoOAccessNaoRespondeNoPrazo(t *testing.T) {
	release := make(chan struct{})
	server := httptest.NewServer(http.HandlerFunc(func(http.ResponseWriter, *http.Request) {
		<-release
	}))
	t.Cleanup(server.Close)
	t.Cleanup(func() { close(release) })
	impatient := server.Client()
	impatient.Timeout = 20 * time.Millisecond

	_, err := NewClient(server.URL, impatient).Of(context.Background(), "token")

	if err == nil || errors.Is(err, core.ErrUnauthenticated) || !strings.Contains(err.Error(), "chamar o access") {
		t.Fatalf("esperava a falha da chamada, recebido %v", err)
	}
}

func TestOfDevolveOCancelamentoDeQuemChamou(t *testing.T) {
	server, _ := accessStub(t, answersWith(meOK, workspacesOK))
	ctx, cancel := context.WithCancel(context.Background())
	cancel()

	_, err := NewClient(server.URL, server.Client()).Of(ctx, "token")

	if !errors.Is(err, context.Canceled) {
		t.Fatalf("esperava o cancelamento, recebido %v", err)
	}
}

func TestOfFalhaComEnderecoInvalido(t *testing.T) {
	_, err := NewClient("http://access\x7f", http.DefaultClient).Of(context.Background(), "token")

	if err == nil || !strings.Contains(err.Error(), "montar a chamada ao access") {
		t.Fatalf("esperava a falha ao montar a chamada, recebido %v", err)
	}
}
