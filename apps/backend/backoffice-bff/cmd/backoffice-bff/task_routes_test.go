package main

import (
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"slices"
	"strings"
	"testing"
	"time"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

const taskContractPath = "../../../task/openapi/openapi.yaml"

func taskThrough(service *stubRelay, request *http.Request) *http.Response {
	return serveThrough(taskRelay, service, &stubProvider{}, request)
}

func taskRoutesFor(taskURL string, client *http.Client) relayRoutesFor {
	return func(sessions *core.Sessions, sessionCookies cookies, _ relayer) relayRoutes {
		return taskRelay(sessions, sessionCookies, relay.NewClient(taskURL, forwardingRequestID(client), taskMaxReplyBytes))
	}
}

func TestTaskRoutesSeguemOContratoDoTask(t *testing.T) {
	contract := relayedOperations(t, contractOperations(t, taskContractPath), changeLogOperation)
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do task: o formato do arquivo mudou")
	}

	for _, operation := range contract {
		if !slices.Contains(taskRoutePatterns, operation) {
			t.Errorf("a operação %q do contrato do task não está na lista do BFF", operation)
		}
	}
	for _, pattern := range taskRoutePatterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota %q da lista do BFF não está no contrato do task", pattern)
		}
	}
}

func TestTaskRoutesLevamAsRotasDaListaSemOPrefixo(t *testing.T) {
	for _, pattern := range taskRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := taskThrough(service, writingFromPanel(httptest.NewRequest(method, path+"?cursor=c-1", nil)))

			if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
				t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
			}
			call := service.calls[0]
			if call.Method != method || call.Path != strings.TrimPrefix(path, panelAPIPrefix) ||
				call.Query != "cursor=c-1" || service.tokens[0] != "token-da-ana" {
				t.Fatalf("chamada inesperada: %+v com %v", call, service.tokens)
			}
		})
	}
}

func TestTaskRoutesEntregamOArquivoComOsCabecalhosDoDownload(t *testing.T) {
	file := binaryFile(500 << 10)
	task, _ := fakeBoard(t, http.StatusOK, downloadHeader(), file)
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/r-1.t-1/files/f-1/content", nil))

	response := serveThrough(taskRoutesFor(task.URL, task.Client()), &stubRelay{}, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusOK || !slices.Equal(body, file) {
		t.Fatalf("esperava o arquivo inteiro, recebido %d com %d bytes", response.StatusCode, len(body))
	}
	for name := range downloadHeader() {
		if response.Header.Get(name) != downloadHeader().Get(name) {
			t.Errorf("o cabeçalho %s deveria chegar ao painel, recebido %q", name, response.Header.Get(name))
		}
	}
}

func TestTaskRoutesRepassamOsFiltrosDaListaSemMexer(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks?state=open&boardId=b-1&cursor=c%2F1", nil))

	response := taskThrough(service, request)

	if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
		t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
	}
	if call := service.calls[0]; call.Path != "/v1/workspaces/ws-1/tasks" || call.Query != "state=open&boardId=b-1&cursor=c%2F1" {
		t.Fatalf("chamada inesperada: %+v", call)
	}
}

func TestTaskRoutesRepassamOsFiltrosDaCaixaSemMexer(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/me/tasks?state=open&cursor=c%2F1", nil))

	response := taskThrough(service, request)

	if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
		t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
	}
	if call := service.calls[0]; call.Method != http.MethodGet || call.Path != "/v1/workspaces/ws-1/me/tasks" ||
		call.Query != "state=open&cursor=c%2F1" {
		t.Fatalf("chamada inesperada: %+v", call)
	}
}

func TestTaskRoutesAceitamOIdDaTarefaComPonto(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/decisions"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/claims"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/claims/current"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/assignments"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/priority"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := taskThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
				t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
			}
			if call := service.calls[0]; call.Path != strings.TrimPrefix(test.path, panelAPIPrefix) {
				t.Fatalf("o id da tarefa com ponto deveria chegar inteiro ao task: %q", call.Path)
			}
		})
	}
}

func TestTaskRoutesRecusamComNotFoundOQueNaoEstaNaLista(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/tasks"},
		{http.MethodGet, "/panel-api/v1/tasks"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/t-1"},
		{http.MethodPatch, "/panel-api/v1/workspaces/ws-1/tasks/t-1"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/t-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/t-1/decisions"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/t-1/decisions"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/t-1/outra"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/t-1/decisions/d-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/t-1/claims"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/t-1/claims"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/t-1/claims/current"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/t-1/claims/current"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/t-1/claims/outra"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/t-1/assignments"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/t-1/assignments"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/t-1/priority"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/t-1/priority"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/t-1/priority"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/me"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/me/tasks"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/me/tasks/t-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/me/boards"},
		{http.MethodGet, "/panel-api/health"},
		{http.MethodGet, "/panel-api/v2/workspaces/ws-1/tasks"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := taskThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
			if len(service.calls) != 0 {
				t.Fatalf("rota fora da lista não deveria chegar ao task: %+v", service.calls)
			}
		})
	}
}

func TestTaskRoutesLevamOsCabecalhosCertosNaIdaENaVolta(t *testing.T) {
	replyHeader := http.Header{
		"Content-Type": {"application/json"},
		"ETag":         {`"3"`},
		"Set-Cookie":   {"interno=1"},
	}
	task, received := fakeService(t, http.StatusAccepted, replyHeader, []byte(`{"receipt":"r-1"}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/decisions", strings.NewReader(`{"action":"complete"}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-1")
	request.Header.Set("If-Match", `"2"`)
	request.Header.Set("Authorization", "Bearer do-navegador")
	request.Header.Set("X-Request-Id", "id-do-painel")

	response := serveThrough(taskRoutesFor(task.URL, task.Client()), &stubRelay{}, &stubProvider{}, request)

	sent := received.header
	if sent.Get("Authorization") != "Bearer token-da-ana" || sent.Get("Idempotency-Key") != "chave-1" ||
		sent.Get("If-Match") != `"2"` || sent.Get("X-Request-Id") != "id-do-painel" {
		t.Fatalf("o task deveria receber o Bearer da sessão, a chave, a revisão e o id: %v", sent)
	}
	if sent.Get("Cookie") != "" {
		t.Fatalf("o cookie não chega ao task: %v", sent)
	}
	if received.path != "/v1/workspaces/ws-1/tasks/run-1.act-1/decisions" || string(received.body) != `{"action":"complete"}` {
		t.Fatalf("o task deveria receber o caminho sem o prefixo, com o ponto do id, e o corpo inteiro: %s %s", received.path, received.body)
	}
	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusAccepted || string(body) != `{"receipt":"r-1"}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if response.Header.Get("ETag") != `"3"` || len(response.Header.Values("Set-Cookie")) != 0 {
		t.Fatalf("o ETag deveria voltar, e o Set-Cookie do task não: %v", response.Header)
	}
}

func TestTaskRoutesLevamAChaveAoAssumirDevolverReatribuirEPriorizar(t *testing.T) {
	cases := []struct{ method, path, body string }{
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/claims", ""},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/claims/current", ""},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/assignments", `{"candidates":[{"kind":"role","id":"r-1"}]}`},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/priority", `{"priority":0}`},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			task, received := fakeService(t, http.StatusOK, jsonHeader(), []byte(`{"taskId":"run-1.act-1"}`))
			request := writingFromPanel(httptest.NewRequest(test.method, test.path, strings.NewReader(test.body)))
			request.Header.Set("Idempotency-Key", "chave-1")

			response := serveThrough(taskRoutesFor(task.URL, task.Client()), &stubRelay{}, &stubProvider{}, request)

			if response.StatusCode != http.StatusOK {
				t.Fatalf("esperava a resposta do task, recebido %d", response.StatusCode)
			}
			sent := received.header
			if received.method != test.method || received.path != strings.TrimPrefix(test.path, panelAPIPrefix) ||
				string(received.body) != test.body {
				t.Fatalf("o task deveria receber o método, o caminho e o corpo como vieram: %s %s %q",
					received.method, received.path, received.body)
			}
			if sent.Get("Idempotency-Key") != "chave-1" || sent.Get("Authorization") != "Bearer token-da-ana" {
				t.Fatalf("o task deveria receber a chave e o Bearer da sessão: %v", sent)
			}
		})
	}
}

func TestTaskRoutesDevolvemOsAtributosDaTarefaComoVieram(t *testing.T) {
	const task = `{"taskId":"run-1.act-1","state":"open","priority":0,"activityState":"active","actualOwner":null}`
	cases := []struct{ label, method, path, body string }{
		{"a caixa", http.MethodGet, "/panel-api/v1/workspaces/ws-1/me/tasks", `{"items":[` + task + `],"nextCursor":null}`},
		{"a lista", http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks", `{"items":[` + task + `],"nextCursor":null}`},
		{"a tarefa", http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1", task},
		{"a prioridade nova", http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/priority", task},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK, Header: jsonHeader(), Body: []byte(test.body)}}

			response := taskThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != http.StatusOK || string(body) != test.body {
				t.Fatalf("esperava o corpo do task como veio, recebido %d %s", response.StatusCode, body)
			}
		})
	}
}

func TestTaskRoutesRepassamOErroDoTaskComoVeio(t *testing.T) {
	cases := []struct {
		label  string
		method string
		path   string
		status int
		body   string
	}{
		{"tarefa fechada", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/decisions", http.StatusConflict,
			`{"error":{"code":"task_closed","message":"A tarefa já foi encerrada","requestId":"r-1"}}`},
		{"execução pausada", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/decisions", http.StatusConflict,
			`{"error":{"code":"run_paused","message":"A execução está pausada","requestId":"r-2"}}`},
		{"sem permissão", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/decisions", http.StatusForbidden,
			`{"error":{"code":"forbidden","message":"Sem permissão","requestId":"r-3"}}`},
		{"tarefa de outro workspace", http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks/run-9.act-1", http.StatusNotFound,
			`{"error":{"code":"not_found","message":"Tarefa não encontrada","requestId":"r-4"}}`},
		{"erro interno", http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks", http.StatusInternalServerError,
			`{"error":{"code":"internal","message":"Erro interno","requestId":"r-5"}}`},
		{"assumida por outra pessoa", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/claims", http.StatusConflict,
			`{"error":{"code":"task_already_claimed","message":"Outra pessoa já assumiu esta tarefa.","requestId":"r-6"}}`},
		{"quem não responde pela tarefa", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/claims", http.StatusForbidden,
			`{"error":{"code":"not_eligible","message":"Você não responde por esta tarefa.","requestId":"r-7"}}`},
		{"devolver a de outra pessoa", http.MethodDelete, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/claims/current", http.StatusForbidden,
			`{"error":{"code":"not_assignee","message":"Só quem assumiu a tarefa pode devolvê-la.","requestId":"r-8"}}`},
		{"pessoa fora do workspace", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/assignments", http.StatusUnprocessableEntity,
			`{"error":{"code":"assignee_not_member","message":"A pessoa escolhida não participa deste espaço de trabalho.","requestId":"r-9"}}`},
		{"prazo vencido", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/decisions", http.StatusConflict,
			`{"error":{"code":"task_expired","message":"O prazo desta tarefa venceu.","requestId":"r-10"}}`},
		{"valor recusado pela API", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/decisions", http.StatusUnprocessableEntity,
			`{"error":{"code":"field_check_refused","message":"CNPJ não encontrado","requestId":"r-11","fields":[{"name":"f-1","message":"CNPJ não encontrado"}]}}`},
		{"limite de conferências", http.MethodPost, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/field-checks", http.StatusTooManyRequests,
			`{"error":{"code":"too_many_checks","message":"Muitas conferências em pouco tempo.","requestId":"r-12"}}`},
		{"prioridade fora da escala", http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/priority", http.StatusBadRequest,
			`{"error":{"code":"invalid_input","message":"Entrada inválida","requestId":"r-13","fields":[{"name":"priority","message":"Fora da escala"}]}}`},
		{"priorizar sem permissão", http.MethodPut, "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/priority", http.StatusForbidden,
			`{"error":{"code":"forbidden","message":"Sem permissão","requestId":"r-14"}}`},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: test.status, Header: jsonHeader(), Body: []byte(test.body)}}

			response := taskThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, strings.NewReader(`{}`))))

			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != test.status || string(body) != test.body {
				t.Fatalf("esperava o erro do task como veio, recebido %d %s", response.StatusCode, body)
			}
		})
	}
}

func TestTaskRoutesRecusamCorpoAcimaDoTeto(t *testing.T) {
	for _, operation := range []string{"decisions", "files", "field-checks"} {
		t.Run(operation, func(t *testing.T) {
			service := &stubRelay{}
			body := strings.Repeat("a", taskMaxRequestBytes+1)

			response := taskThrough(service, writingFromPanel(httptest.NewRequest(http.MethodPost,
				"/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1/"+operation, strings.NewReader(body))))

			if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
				t.Fatalf("esperava 413 payload_too_large, recebido %d", response.StatusCode)
			}
			if len(service.calls) != 0 {
				t.Fatal("corpo grande demais não deveria chegar ao task")
			}
		})
	}
}

func TestTaskRoutesComOTaskForaDoArRespondem502NoCorpoDoBFF(t *testing.T) {
	internal := errors.New("dial tcp 10.0.0.9:443: connection refused")
	service := &stubRelay{failWith: map[string]error{"token-da-ana": internal}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/tasks", nil))
	request.Header.Set("X-Request-Id", "id-do-painel")

	response := taskThrough(service, request)

	body, _ := io.ReadAll(response.Body)
	want := `{"error":{"code":"task_unavailable","message":"Não foi possível falar com o serviço de tarefas agora","requestId":"id-do-painel"}}`
	if response.StatusCode != http.StatusBadGateway || strings.TrimSpace(string(body)) != want {
		t.Fatalf("esperava 502 task_unavailable sem o detalhe, recebido %d %s", response.StatusCode, body)
	}
}

func TestTaskTimeoutNaoFicaAbaixoDoDoBoardEFicaAbaixoDoLimiteDaFuncao(t *testing.T) {
	const functionTimeout = 29 * time.Second

	if taskTimeout < boardTimeout {
		t.Fatalf("o prazo de %s é menor que o do board (%s), que cobre a partida a frio medida", taskTimeout, boardTimeout)
	}
	if worst := taskTimeout + providerTimeout + taskTimeout; worst >= functionTimeout {
		t.Fatalf("chamar, renovar e chamar de novo leva até %s, acima dos %s da função", worst, functionTimeout)
	}
}
