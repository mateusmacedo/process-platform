package access

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"sync"
	"testing"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

type recordedCall struct {
	path          string
	authorization string
}

type stubbedAnswer struct {
	status int
	body   string
}

// NOTE: o servidor de teste registra a chamada em outra goroutine, então o
// registro tem trava.
type callLog struct {
	mu    sync.Mutex
	calls []recordedCall
}

func (l *callLog) record(call recordedCall) {
	l.mu.Lock()
	defer l.mu.Unlock()
	l.calls = append(l.calls, call)
}

func (l *callLog) all() []recordedCall {
	l.mu.Lock()
	defer l.mu.Unlock()
	return append([]recordedCall{}, l.calls...)
}

func accessStub(t *testing.T, me stubbedAnswer) (*httptest.Server, *callLog) {
	t.Helper()
	log := &callLog{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		log.record(recordedCall{path: r.URL.Path, authorization: r.Header.Get("Authorization")})
		if r.URL.Path != mePath {
			w.WriteHeader(http.StatusNotFound)
			return
		}
		w.Header().Set("content-type", "application/json")
		w.WriteHeader(me.status)
		_, _ = w.Write([]byte(me.body))
	}))
	t.Cleanup(server.Close)
	return server, log
}

const meBody = `{"id":"p-1","name":"Ana","email":"ana@example.com","platformAdmin":true,` +
	`"workspaces":[{"id":"w-1","name":"Jurídico","permissions":["boards:read","tasks:read"]}]}`

var meOK = stubbedAnswer{http.StatusOK, meBody}

func TestOfLeOIdQuemAdministraEOsWorkspacesSoDoMe(t *testing.T) {
	server, log := accessStub(t, meOK)

	authorization, err := NewClient(server.URL+"/", server.Client()).Of(context.Background(), "token-da-ana")

	want := core.Authorization{
		PersonID:      "p-1",
		PlatformAdmin: true,
		Workspaces: []core.WorkspaceAccess{
			{ID: "w-1", Name: "Jurídico", Permissions: []string{"boards:read", "tasks:read"}},
		},
	}
	if err != nil || !reflect.DeepEqual(authorization, want) {
		t.Fatalf("autorização inesperada: %+v, erro %v", authorization, err)
	}
	wantCalls := []recordedCall{{path: "/me", authorization: "Bearer token-da-ana"}}
	if calls := log.all(); !reflect.DeepEqual(calls, wantCalls) {
		t.Fatalf("chamadas esperadas %+v, feitas %+v", wantCalls, calls)
	}
}

func TestOfSemWorkspacesDevolveAListaVazia(t *testing.T) {
	cases := map[string]string{
		"lista vazia":   `{"platformAdmin":false,"workspaces":[]}`,
		"lista ausente": `{"platformAdmin":false}`,
	}
	for name, body := range cases {
		t.Run(name, func(t *testing.T) {
			server, _ := accessStub(t, stubbedAnswer{http.StatusOK, body})

			authorization, err := NewClient(server.URL, server.Client()).Of(context.Background(), "token")

			if err != nil || authorization.Workspaces == nil || len(authorization.Workspaces) != 0 {
				t.Fatalf("esperava a lista vazia, recebido %+v, erro %v", authorization, err)
			}
		})
	}
}

func TestOfSemAccessTokenNaoChamaAAPI(t *testing.T) {
	server, log := accessStub(t, meOK)

	_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "")

	if calls := log.all(); !errors.Is(err, core.ErrUnauthenticated) || len(calls) != 0 {
		t.Fatalf("esperava sessão não autenticada sem chamada: erro %v, chamadas %d", err, len(calls))
	}
}

func TestOfTrataARecusaDoTokenComoSessaoNaoAutenticada(t *testing.T) {
	server, _ := accessStub(t, stubbedAnswer{http.StatusUnauthorized, ""})

	_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "vencido")

	if !errors.Is(err, core.ErrUnauthenticated) {
		t.Fatalf("esperava sessão não autenticada, recebido %v", err)
	}
}

func TestOfTrataAPessoaDesativadaComoSessaoNaoAutenticada(t *testing.T) {
	server, _ := accessStub(t, stubbedAnswer{http.StatusForbidden, `{"error":{"code":"person_inactive"}}`})
	_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "token")
	if !errors.Is(err, core.ErrPersonInactive) || !errors.Is(err, core.ErrUnauthenticated) {
		t.Fatalf("esperava sessão não autenticada por pessoa desativada, recebido %v", err)
	}
}

func TestOfTrataAIdentidadeQueOProvedorNaoConheceComoSessaoNaoAutenticada(t *testing.T) {
	server, _ := accessStub(t, stubbedAnswer{http.StatusNotFound, `{"error":{"code":"identity_not_found"}}`})
	_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "token")
	if !errors.Is(err, core.ErrUnauthenticated) || errors.Is(err, core.ErrPersonInactive) {
		t.Fatalf("esperava sessão não autenticada, recebido %v", err)
	}
}

func TestOfNaoTrataORecursoAusenteComoSessaoNaoAutenticada(t *testing.T) {
	server, _ := accessStub(t, stubbedAnswer{http.StatusNotFound, "Not Found"})
	_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "token")
	if err == nil || errors.Is(err, core.ErrUnauthenticated) || !strings.Contains(err.Error(), "o access respondeu 404 em /me") {
		t.Fatalf("esperava a falha do 404, recebido %v", err)
	}
}

func TestOfNaoTrataOutroCodigoDeRecusaComoSessaoNaoAutenticada(t *testing.T) {
	server, _ := accessStub(t, stubbedAnswer{http.StatusForbidden, `{"error":{"code":"forbidden"}}`})
	_, err := NewClient(server.URL, server.Client()).Of(context.Background(), "token")
	if err == nil || errors.Is(err, core.ErrUnauthenticated) || !strings.Contains(err.Error(), "o access respondeu 403 em /me") {
		t.Fatalf("esperava a falha do 403, recebido %v", err)
	}
}

func TestOfFalhaSemConfundirComSessaoExpirada(t *testing.T) {
	cases := map[string]struct {
		me   stubbedAnswer
		want string
	}{
		"erro interno": {
			stubbedAnswer{http.StatusInternalServerError, `{"error":{"code":"internal"}}`},
			"o access respondeu 500 em /me",
		},
		"resposta que não é JSON": {
			stubbedAnswer{http.StatusOK, "<html>"},
			"ler a resposta do access",
		},
		"recusa por outra condição": {
			stubbedAnswer{http.StatusForbidden, ""},
			"o access respondeu 403 em /me",
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			server, _ := accessStub(t, test.me)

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
	server, _ := accessStub(t, meOK)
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
