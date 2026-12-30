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

const processContractPath = "../../../process/openapi/openapi.yaml"

func processThrough(service *stubRelay, provider sessionStub, request *http.Request) *http.Response {
	return serveThrough(processRelay, service, provider, request)
}

func processRoutesFor(processURL string, client *http.Client) relayRoutesFor {
	return func(sessions *core.Sessions, sessionCookies cookies, _ relayer) relayRoutes {
		return processRelay(sessions, sessionCookies, relay.NewClient(processURL, forwardingRequestID(client), processMaxReplyBytes))
	}
}

// receivedByProcess é o que o process falso recebeu do BFF.
type receivedByProcess struct {
	header http.Header
	path   string
	query  string
	body   []byte
}

func fakeProcess(t *testing.T, status int, header http.Header, body []byte) (*httptest.Server, *receivedByProcess) {
	t.Helper()
	received := &receivedByProcess{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		received.header = r.Header.Clone()
		received.path = r.URL.Path
		received.query = r.URL.RawQuery
		received.body, _ = io.ReadAll(r.Body)
		for name, values := range header {
			w.Header()[name] = values
		}
		w.WriteHeader(status)
		_, _ = w.Write(body)
	}))
	t.Cleanup(server.Close)
	return server, received
}

func TestProcessRoutesSeguemOContratoDoProcess(t *testing.T) {
	contract := contractOperations(t, processContractPath)
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do process: o formato do arquivo mudou")
	}

	for _, operation := range contract {
		if !slices.Contains(processRoutePatterns, operation) {
			t.Errorf("a operação %q do contrato do process não está na lista do BFF", operation)
		}
	}
	for _, pattern := range processRoutePatterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota %q da lista do BFF não está no contrato do process", pattern)
		}
	}
}

func TestProcessRoutesLevamAsRotasDaListaSemOPrefixo(t *testing.T) {
	for _, pattern := range processRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := processThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(method, path+"?cursor=c-1", nil)))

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

func TestProcessRoutesLevamOsDoisLadosDaComparacao(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-1/comparisons?from=draft&to=3", nil))

	response := processThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
		t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
	}
	if call := service.calls[0]; call.Path != "/v1/workspaces/ws-1/processes/p-1/comparisons" || call.Query != "from=draft&to=3" {
		t.Fatalf("chamada inesperada: %+v", call)
	}
}

func TestProcessRoutesLevamOFiltroDosParceirosPorTipo(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/partners?type=role", nil))

	response := processThrough(service, &stubProvider{}, request)

	if response.StatusCode != http.StatusOK || len(service.calls) != 1 {
		t.Fatalf("esperava a chamada repassada, recebido %d e %d chamadas", response.StatusCode, len(service.calls))
	}
	if call := service.calls[0]; call.Path != "/v1/workspaces/ws-1/partners" || call.Query != "type=role" {
		t.Fatalf("chamada inesperada: %+v", call)
	}
}

func TestProcessRoutesRecusamComNotFoundOQueNaoEstaNaLista(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/process-definitions"},
		{http.MethodPost, "/panel-api/process-definitions"},
		{http.MethodGet, "/panel-api/process-definitions/process-1"},
		{http.MethodPut, "/panel-api/process-definitions/process-1"},
		{http.MethodGet, "/panel-api/v1/node-types"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/node-types"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/node-types/task"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/processes"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/processes/p-1"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/processes/p-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/draft"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/processes/p-1/draft"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/processes/p-1/draft/revisions/3"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/processes/p-1/draft/revisions/3"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-1/draft/revisions/3/restore"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/processes/p-1/sample-sets"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/sample-sets/s-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-1/validations"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-1/contract-readings"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/contract-readings/1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-1/simulations"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/comparisons"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/processes/p-1/versions/1"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/processes/p-1/versions/1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-1/versions/1/deactivation"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-1/versions/1/outra"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/activity-types"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/activity-types/http.request.v1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/schema-conversions"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/schema-conversions/1"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/connections"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/connections"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/connections/c-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/connections/c-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/connections/c-1/secret"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/partners"},
		{http.MethodDelete, "/panel-api/v1/workspaces/ws-1/partners"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/partners/pa-1"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/partners/pa-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/partners/pa-1/usages"},
		{http.MethodGet, "/panel-api/health"},
		{http.MethodGet, "/panel-api/q/openapi"},
		{http.MethodGet, "/panel-api/v2/workspaces/ws-1/processes"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := processThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
			if response.Header.Get("Cache-Control") != "no-store" {
				t.Fatalf("o 404 do BFF não deveria ir para o cache: %v", response.Header)
			}
			if len(service.calls) != 0 {
				t.Fatalf("rota fora da lista não deveria chegar ao process: %+v", service.calls)
			}
		})
	}
}

func TestProcessRoutesNaoSaemDoPrefixoPorCaminhoComPontos(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := writingFromPanel(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/../../../../../auth/session", nil))

	response := processThrough(service, &stubProvider{}, request)

	if response.StatusCode == http.StatusOK || len(service.calls) != 0 {
		t.Fatalf("o caminho com pontos não deveria chegar ao process: %d, %d chamadas", response.StatusCode, len(service.calls))
	}
}

func TestProcessRoutesLevamOsCabecalhosCertosNaIdaENaVolta(t *testing.T) {
	replyHeader := http.Header{
		"Content-Type": {"application/json"},
		"ETag":         {`"4"`},
		"Location":     {"/v1/workspaces/ws-1/processes/p-1/versions/3"},
		"Set-Cookie":   {"interno=1"},
		"X-Request-Id": {"id-do-process"},
	}
	process, received := fakeProcess(t, http.StatusCreated, replyHeader, []byte(`{"version":3}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/processes/p-1/versions", strings.NewReader(`{"revision":4}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-1")
	request.Header.Set("If-Match", `"4"`)
	request.Header.Set("Authorization", "Bearer do-navegador")
	request.Header.Set("X-Request-Id", "id-do-painel")
	request.Header.Set("Keep-Alive", "timeout=5")
	request.Header.Set("X-Fora-Da-Lista", "1")

	response := serveThrough(processRoutesFor(process.URL, process.Client()), &stubRelay{}, &stubProvider{}, request)

	sent := received.header
	if sent.Get("Authorization") != "Bearer token-da-ana" || sent.Get("Idempotency-Key") != "chave-1" ||
		sent.Get("If-Match") != `"4"` || sent.Get("Content-Type") != "application/json" ||
		sent.Get("X-Request-Id") != "id-do-painel" {
		t.Fatalf("o process deveria receber o Bearer da sessão, a chave, a revisão, o tipo e o id: %v", sent)
	}
	if sent.Get("Cookie") != "" || sent.Get("Keep-Alive") != "" || sent.Get("X-Fora-Da-Lista") != "" {
		t.Fatalf("cookie, cabeçalho de salto e cabeçalho fora da lista não chegam ao process: %v", sent)
	}
	if received.path != "/v1/workspaces/ws-1/processes/p-1/versions" || string(received.body) != `{"revision":4}` {
		t.Fatalf("o process deveria receber o caminho sem o prefixo e o corpo inteiro: %s %s", received.path, received.body)
	}
	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusCreated || string(body) != `{"version":3}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if response.Header.Get("ETag") != `"4"` || response.Header.Get("Content-Type") != "application/json" ||
		response.Header.Get("Cache-Control") != "no-store" || response.Header.Get("X-Request-Id") != "id-do-painel" {
		t.Fatalf("cabeçalhos de volta inesperados: %v", response.Header)
	}
	if response.Header.Get("Location") != "/panel-api/v1/workspaces/ws-1/processes/p-1/versions/3" {
		t.Fatalf("o Location deveria voltar sob o prefixo do BFF: %q", response.Header.Get("Location"))
	}
	if len(response.Header.Values("Set-Cookie")) != 0 {
		t.Fatalf("o Set-Cookie do process não volta ao painel: %v", response.Header)
	}
}

func TestProcessRoutesLevamARevisaoDaConexaoNaIdaENaVolta(t *testing.T) {
	cases := []struct {
		label       string
		method      string
		status      int
		requestBody string
		replyHeader http.Header
		replyBody   string
		wantETag    string
	}{
		{"alteração com o segredo novo", http.MethodPatch, http.StatusOK, `{"name":"ERP","secret":"s3gr3d0"}`,
			http.Header{"Content-Type": {"application/json"}, "Etag": {`"4"`}},
			`{"connectionId":"c-1","revision":4,"secretConfigured":true}`, `"4"`},
		{"remoção", http.MethodDelete, http.StatusNoContent, "", http.Header{}, "", ""},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			process, received := fakeProcess(t, test.status, test.replyHeader, []byte(test.replyBody))
			request := writingFromPanel(httptest.NewRequest(test.method,
				"/panel-api/v1/workspaces/ws-1/connections/c-1", strings.NewReader(test.requestBody)))
			request.Header.Set("Content-Type", "application/json")
			request.Header.Set("If-Match", `"3"`)

			response := serveThrough(processRoutesFor(process.URL, process.Client()), &stubRelay{}, &stubProvider{}, request)

			if received.path != "/v1/workspaces/ws-1/connections/c-1" || received.header.Get("If-Match") != `"3"` ||
				string(received.body) != test.requestBody {
				t.Fatalf("o process deveria receber o caminho sem o prefixo, a revisão e o corpo inteiro: %s %v %s",
					received.path, received.header, received.body)
			}
			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != test.status || string(body) != test.replyBody ||
				response.Header.Get("ETag") != test.wantETag {
				t.Fatalf("esperava a resposta do process como veio, recebido %d %v %s", response.StatusCode, response.Header, body)
			}
		})
	}
}

func TestProcessRoutesRepassamOErroDoProcessComoVeio(t *testing.T) {
	cases := []struct {
		label  string
		method string
		path   string
		status int
		body   string
	}{
		{"grafo inválido", http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/versions", http.StatusUnprocessableEntity,
			`{"error":{"code":"invalid_graph","message":"O grafo tem erros","requestId":"r-1","issues":[{"code":"missing_end","nodeId":"n-1"}]}}`},
		{"revisão velha", http.MethodPut, "/panel-api/v1/workspaces/ws-1/processes/p-1/draft", http.StatusPreconditionFailed,
			`{"error":{"code":"precondition_failed","message":"O rascunho mudou","requestId":"r-2"}}`},
		{"sem If-Match", http.MethodPut, "/panel-api/v1/workspaces/ws-1/processes/p-1/draft", http.StatusPreconditionRequired,
			`{"error":{"code":"precondition_required","message":"Informe a revisão","requestId":"r-3"}}`},
		{"nome em uso", http.MethodPatch, "/panel-api/v1/workspaces/ws-1/processes/p-1", http.StatusConflict,
			`{"error":{"code":"name_taken","message":"Já existe um processo com esse nome","requestId":"r-4"}}`},
		{"revisão já publicada", http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/versions", http.StatusConflict,
			`{"error":{"code":"revision_already_published","message":"A revisão já virou versão","requestId":"r-5"}}`},
		{"sem permissão", http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/versions", http.StatusForbidden,
			`{"error":{"code":"forbidden","message":"Sem permissão","requestId":"r-6"}}`},
		{"de outro workspace", http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes/p-9", http.StatusNotFound,
			`{"error":{"code":"not_found","message":"Processo não encontrado","requestId":"r-7"}}`},
		{"erro interno", http.MethodGet, "/panel-api/v1/workspaces/ws-1/node-types", http.StatusInternalServerError,
			`{"error":{"code":"internal","message":"Erro interno","requestId":"r-8"}}`},
		{"conexão em uso", http.MethodDelete, "/panel-api/v1/workspaces/ws-1/connections/c-1", http.StatusConflict,
			`{"error":{"code":"connection_in_use","message":"Uma versão publicada usa a conexão","requestId":"r-9"}}`},
		{"nome de conexão em uso", http.MethodPost, "/panel-api/v1/workspaces/ws-1/connections", http.StatusConflict,
			`{"error":{"code":"connection_name_taken","message":"Já existe uma conexão com esse nome","requestId":"r-10"}}`},
		{"destino inválido", http.MethodPost, "/panel-api/v1/workspaces/ws-1/connections", http.StatusUnprocessableEntity,
			`{"error":{"code":"invalid_destination","message":"O destino não serve ao tipo","requestId":"r-11"}}`},
		{"segredo sem cabeçalho", http.MethodPatch, "/panel-api/v1/workspaces/ws-1/connections/c-1", http.StatusBadRequest,
			`{"error":{"code":"invalid_input","message":"Informe o cabeçalho que leva o segredo","requestId":"r-12"}}`},
		{"conexão sem If-Match", http.MethodPatch, "/panel-api/v1/workspaces/ws-1/connections/c-1", http.StatusPreconditionRequired,
			`{"error":{"code":"precondition_required","message":"Informe a revisão","requestId":"r-13"}}`},
		{"conexão de outro workspace", http.MethodGet, "/panel-api/v1/workspaces/ws-1/connections/c-9", http.StatusNotFound,
			`{"error":{"code":"connection_not_found","message":"Conexão não encontrada","requestId":"r-14"}}`},
		{"nome de parceiro em uso", http.MethodPost, "/panel-api/v1/workspaces/ws-1/partners", http.StatusConflict,
			`{"error":{"code":"conflict","message":"Outro parceiro do mesmo tipo já tem esse nome","requestId":"r-15"}}`},
		{"parceiro com revisão velha", http.MethodPatch, "/panel-api/v1/workspaces/ws-1/partners/pa-1", http.StatusPreconditionFailed,
			`{"error":{"code":"precondition_failed","message":"O parceiro mudou","requestId":"r-16"}}`},
		{"remoção de parceiro sem If-Match", http.MethodDelete, "/panel-api/v1/workspaces/ws-1/partners/pa-1", http.StatusPreconditionRequired,
			`{"error":{"code":"precondition_required","message":"Informe a revisão","requestId":"r-17"}}`},
		{"parceiro de outro workspace", http.MethodGet, "/panel-api/v1/workspaces/ws-1/partners/pa-9", http.StatusNotFound,
			`{"error":{"code":"not_found","message":"Parceiro não encontrado","requestId":"r-18"}}`},
		{"arquivo que não é JSON Schema", http.MethodPost, "/panel-api/v1/workspaces/ws-1/schema-conversions", http.StatusBadRequest,
			`{"error":{"code":"invalid_input","message":"O arquivo não é um JSON válido.","requestId":"r-19"}}`},
		{"contrato de formato desconhecido", http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/contract-readings", http.StatusBadRequest,
			`{"error":{"code":"contract_format_unknown","message":"O formato do arquivo não foi reconhecido.","requestId":"r-20"}}`},
		{"contrato maior que o limite", http.MethodPost, "/panel-api/v1/workspaces/ws-1/processes/p-1/contract-readings", http.StatusRequestEntityTooLarge,
			`{"error":{"code":"contract_too_large","message":"O arquivo tem mais de 2 MB.","requestId":"r-21"}}`},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: test.status, Header: jsonHeader(), Body: []byte(test.body)}}

			response := processThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(test.method, test.path, strings.NewReader(`{}`))))

			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != test.status || string(body) != test.body {
				t.Fatalf("esperava o erro do process como veio, recebido %d %s", response.StatusCode, body)
			}
			if response.Header.Get("Content-Type") != "application/json" {
				t.Fatalf("tipo de conteúdo inesperado: %q", response.Header.Get("Content-Type"))
			}
		})
	}
}

func TestProcessRoutesAceitamOGrafoMaiorQueOTetoDoBoard(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	graph := strings.Repeat("a", boardMaxRequestBytes+1)

	response := processThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(http.MethodPut,
		"/panel-api/v1/workspaces/ws-1/processes/p-1/draft", strings.NewReader(graph))))

	if response.StatusCode != http.StatusOK || len(service.calls) != 1 || len(service.calls[0].Body) != len(graph) {
		t.Fatalf("esperava o grafo inteiro repassado, recebido %d", response.StatusCode)
	}
}

func TestProcessRoutesRecusamCorpoAcimaDoTeto(t *testing.T) {
	service := &stubRelay{}
	graph := strings.Repeat("a", processMaxRequestBytes+1)

	response := processThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/processes/p-1/simulations", strings.NewReader(graph))))

	if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
		t.Fatalf("esperava 413 payload_too_large, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 0 {
		t.Fatal("corpo grande demais não deveria chegar ao process")
	}
}

func TestProcessRoutesRenovamOTokenRecusadoERepetemUmaVez(t *testing.T) {
	service := &stubRelay{
		reply:    relay.Reply{Status: http.StatusOK, Body: []byte(`{"items":[]}`)},
		failWith: map[string]error{"token-da-ana": core.ErrUnauthenticated},
	}
	provider := &stubProvider{refreshed: core.Tokens{AccessToken: "token-novo", IDToken: "id-novo", ExpiresIn: 3600e9}}

	response := processThrough(service, provider, signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes", nil)))

	if response.StatusCode != http.StatusOK {
		t.Fatalf("esperava 200 depois de renovar, recebido %d", response.StatusCode)
	}
	if strings.Join(service.tokens, ",") != "token-da-ana,token-novo" {
		t.Fatalf("esperava uma repetição com o token novo, chamadas com %v", service.tokens)
	}
	if cookie := cookieNamed(response, accessCookie); cookie == nil || cookie.Value != "token-novo" {
		t.Fatalf("esperava o cookie do token novo, recebido %+v", cookie)
	}
}

func TestProcessRoutesSemSessaoRespondem401ELimpamOsCookies(t *testing.T) {
	service := &stubRelay{}

	response := processThrough(service, &stubProvider{}, httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes", nil))

	if response.StatusCode != http.StatusUnauthorized || errorCode(t, response) != "unauthenticated" {
		t.Fatalf("esperava 401, recebido %d", response.StatusCode)
	}
	if cookie := cookieNamed(response, refreshCookie); cookie == nil || cookie.MaxAge >= 0 {
		t.Fatalf("esperava o cookie de refresh apagado, recebido %+v", cookie)
	}
	if len(service.calls) != 0 {
		t.Fatal("sem sessão, o process não deveria ser chamado")
	}
}

func TestProcessRoutesComOProcessForaDoArRespondem502NoCorpoDoBFF(t *testing.T) {
	internal := errors.New("dial tcp 10.0.0.9:443: connection refused")
	service := &stubRelay{failWith: map[string]error{"token-da-ana": internal}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/processes", nil))
	request.Header.Set("X-Request-Id", "id-do-painel")

	response := processThrough(service, &stubProvider{}, request)

	body, _ := io.ReadAll(response.Body)
	want := `{"error":{"code":"process_unavailable","message":"Não foi possível falar com o serviço de processos agora","requestId":"id-do-painel"}}`
	if response.StatusCode != http.StatusBadGateway || strings.TrimSpace(string(body)) != want {
		t.Fatalf("esperava 502 process_unavailable sem o detalhe, recebido %d %s", response.StatusCode, body)
	}
}

func TestProcessTimeoutNaoFicaAbaixoDoDoBoardEFicaAbaixoDoLimiteDaFuncao(t *testing.T) {
	const functionTimeout = 29 * time.Second

	if processTimeout < boardTimeout {
		t.Fatalf("o prazo de %s é menor que o do board (%s), que cobre a partida a frio medida", processTimeout, boardTimeout)
	}
	if worst := processTimeout + providerTimeout + processTimeout; worst >= functionTimeout {
		t.Fatalf("chamar, renovar e chamar de novo leva até %s, acima dos %s da função", worst, functionTimeout)
	}
}
