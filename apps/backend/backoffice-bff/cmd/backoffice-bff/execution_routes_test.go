package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

type executionServices struct {
	board *stubRelay
	run   *stubRelay
	task  *stubRelay
}

func newExecutionServices() executionServices {
	return executionServices{
		board: &stubRelay{reply: relay.Reply{Status: http.StatusOK}},
		run:   &stubRelay{reply: relay.Reply{Status: http.StatusOK}},
		task:  &stubRelay{reply: relay.Reply{Status: http.StatusOK}},
	}
}

func (s executionServices) router() http.Handler {
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		panic(err)
	}
	sessions := core.NewSessions(&stubProvider{}, &stubAuthorizations{})
	sessionCookies := cookies{}
	return newRouter(authHandlers{sessions: sessions, publicBaseURL: panelURL}, protection,
		boardRelay(sessions, sessionCookies, s.board),
		runRelay(sessions, sessionCookies, s.run),
		taskRelay(sessions, sessionCookies, s.task))
}

func (s executionServices) callsByOwner() map[string]int {
	return map[string]int{"board": len(s.board.calls), "run": len(s.run.calls), "task": len(s.task.calls)}
}

func TestRotasDaExecucaoVaoAoServicoDono(t *testing.T) {
	const workspace = "/panel-api/v1/workspaces/ws-1"
	cases := []struct {
		label  string
		method string
		path   string
		owner  string
	}{
		{"vínculos do quadro", http.MethodGet, workspace + "/boards/b-1/bindings", "board"},
		{"gravar o vínculo", http.MethodPut, workspace + "/boards/b-1/bindings/main", "board"},
		{"iniciar a execução do cartão", http.MethodPost, workspace + "/cards/c-1/runs", "board"},
		{"delegar a etapa a um cartão filho", http.MethodPost, workspace + "/cards/c-1/delegations", "board"},
		{"execuções do cartão", http.MethodGet, workspace + "/cards/c-1/runs", "run"},
		{"lista de execuções", http.MethodGet, workspace + "/runs", "run"},
		{"a execução", http.MethodGet, workspace + "/runs/run-1", "run"},
		{"linha do tempo", http.MethodGet, workspace + "/runs/run-1/timeline", "run"},
		{"cancelar", http.MethodPost, workspace + "/runs/run-1/cancellations", "run"},
		{"pausar", http.MethodPost, workspace + "/runs/run-1/pauses", "run"},
		{"retomar", http.MethodPost, workspace + "/runs/run-1/resumptions", "run"},
		{"lista de tarefas", http.MethodGet, workspace + "/tasks", "task"},
		{"a tarefa", http.MethodGet, workspace + "/tasks/run-1.act-1", "task"},
		{"decidir a tarefa", http.MethodPost, workspace + "/tasks/run-1.act-1/decisions", "task"},
		{"minhas tarefas", http.MethodGet, workspace + "/me/tasks", "task"},
		{"histórico da tarefa", http.MethodGet, workspace + "/tasks/run-1.act-1/activity", "task"},
		{"assumir a tarefa", http.MethodPost, workspace + "/tasks/run-1.act-1/claims", "task"},
		{"devolver a tarefa", http.MethodDelete, workspace + "/tasks/run-1.act-1/claims/current", "task"},
		{"reatribuir a tarefa", http.MethodPost, workspace + "/tasks/run-1.act-1/assignments", "task"},
		{"alterar a prioridade da tarefa", http.MethodPut, workspace + "/tasks/run-1.act-1/priority", "task"},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			services := newExecutionServices()
			recorder := httptest.NewRecorder()

			services.router().ServeHTTP(recorder, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if recorder.Code != http.StatusOK {
				t.Fatalf("esperava a chamada repassada, recebido %d", recorder.Code)
			}
			for owner, calls := range services.callsByOwner() {
				want := 0
				if owner == test.owner {
					want = 1
				}
				if calls != want {
					t.Errorf("o %s deveria receber %d chamada(s), recebeu %d", owner, want, calls)
				}
			}
		})
	}
}

func TestRegistroDeMudancasDosDonosNaoPassaPeloRepasse(t *testing.T) {
	services := newExecutionServices()
	recorder := httptest.NewRecorder()

	services.router().ServeHTTP(recorder, signedIn(httptest.NewRequest(http.MethodGet,
		"/panel-api/v1/workspaces/ws-1/changes?after=c-1", nil)))

	if recorder.Code != http.StatusNotFound || errorCode(t, recorder.Result()) != "not_found" {
		t.Fatalf("esperava 404 not_found, recebido %d", recorder.Code)
	}
	for owner, calls := range services.callsByOwner() {
		if calls != 0 {
			t.Errorf("o registro de mudanças não deveria chegar ao %s pelo repasse: %d chamada(s)", owner, calls)
		}
	}
}

func TestInicioDaExecucaoDevolveOLocationQueOPainelAlcancaNoRun(t *testing.T) {
	services := newExecutionServices()
	services.board.reply = relay.Reply{
		Status: http.StatusAccepted,
		Header: http.Header{"Location": {"/v1/workspaces/ws-1/runs/run-1"}},
		Body:   []byte(`{"runId":"run-1"}`),
	}
	router := services.router()
	started := httptest.NewRecorder()

	router.ServeHTTP(started, writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/cards/c-1/runs", strings.NewReader(`{"bindingKey":"main"}`))))

	location := started.Header().Get("Location")
	if started.Code != http.StatusAccepted || location != "/panel-api/v1/workspaces/ws-1/runs/run-1" {
		t.Fatalf("esperava 202 com o Location sob o prefixo do BFF, recebido %d %q", started.Code, location)
	}
	followed := httptest.NewRecorder()

	router.ServeHTTP(followed, signedIn(httptest.NewRequest(http.MethodGet, location, nil)))

	if followed.Code != http.StatusOK || len(services.run.calls) != 1 || services.run.calls[0].Path != "/v1/workspaces/ws-1/runs/run-1" {
		t.Fatalf("o Location deveria levar ao run: %d, chamadas ao run %+v", followed.Code, services.run.calls)
	}
}
