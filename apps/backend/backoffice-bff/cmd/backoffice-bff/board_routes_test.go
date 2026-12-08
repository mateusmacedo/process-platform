package main

import (
	"bufio"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"regexp"
	"slices"
	"strings"
	"testing"
	"time"

	"apps/backend/backoffice-bff/internal/relay"
)

const boardContractPath = "../../../board/openapi/openapi.yaml"

var (
	contractPathLine   = regexp.MustCompile(`^  (/\S+):$`)
	contractMethodLine = regexp.MustCompile(`^    (get|post|put|patch|delete):$`)
	routeParameter     = regexp.MustCompile(`\{([^}]+)\}`)
)

func boardThrough(service *stubRelay, request *http.Request) *http.Response {
	return serveThrough(boardRelay, service, &stubProvider{}, request)
}

func samplePath(pattern string) (method, path string) {
	method, path, _ = strings.Cut(pattern, " ")
	return method, routeParameter.ReplaceAllString(path, "$1-1")
}

func boardContractOperations(t *testing.T) []string {
	t.Helper()
	file, err := os.Open(boardContractPath)
	if err != nil {
		t.Fatalf("contrato do board ilegível: %v", err)
	}
	t.Cleanup(func() { _ = file.Close() })

	scanner := bufio.NewScanner(file)
	scanner.Buffer(make([]byte, 0, 64<<10), 1<<20)
	var operations []string
	inPaths, path := false, ""
	for scanner.Scan() {
		line := scanner.Text()
		if line == "paths:" {
			inPaths = true
			continue
		}
		if !inPaths {
			continue
		}
		if isTopLevelKey(line) {
			break
		}
		if match := contractPathLine.FindStringSubmatch(line); match != nil {
			path = match[1]
		}
		if match := contractMethodLine.FindStringSubmatch(line); match != nil {
			operations = append(operations, strings.ToUpper(match[1])+" "+panelAPIPrefix+path)
		}
	}
	if err := scanner.Err(); err != nil {
		t.Fatalf("contrato do board ilegível: %v", err)
	}
	return operations
}

func isTopLevelKey(line string) bool {
	return line != "" && line[0] != ' '
}

func TestBoardRoutesSeguemOContratoDoBoard(t *testing.T) {
	contract := boardContractOperations(t)
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do board: o formato do arquivo mudou")
	}

	for _, operation := range contract {
		if !slices.Contains(boardRoutePatterns, operation) {
			t.Errorf("a operação %q do contrato do board não está na lista do BFF", operation)
		}
	}
	for _, pattern := range boardRoutePatterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota %q da lista do BFF não está no contrato do board", pattern)
		}
	}
}

func TestBoardRoutesLevamAsRotasDoContratoSemOPrefixo(t *testing.T) {
	for _, pattern := range boardRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := boardThrough(service, writingFromPanel(httptest.NewRequest(method, path+"?cursor=c-1", nil)))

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

func TestBoardRoutesRecusamComNotFoundOQueNaoEstaNaLista(t *testing.T) {
	cases := []struct{ method, path string }{
		{http.MethodGet, "/panel-api/boards"},
		{http.MethodPut, "/panel-api/boards/board-1"},
		{http.MethodGet, "/panel-api/v1/workspaces"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1"},
		{http.MethodPut, "/panel-api/v1/workspaces/ws-1/boards"},
		{http.MethodPost, "/panel-api/v1/workspaces/ws-1/cards/card-1"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/cards/card-1/attachments/a-1/content/outro"},
		{http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards/board-1/cards/card-1"},
		{http.MethodGet, "/panel-api/health"},
		{http.MethodGet, "/panel-api/q/openapi"},
		{http.MethodGet, "/panel-api/v2/workspaces/ws-1/boards"},
	}
	for _, test := range cases {
		t.Run(test.method+" "+test.path, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			response := boardThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, nil)))

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
			if len(service.calls) != 0 {
				t.Fatalf("rota fora da lista não deveria chegar ao board: %+v", service.calls)
			}
		})
	}
}

func TestBoardRoutesNaoSaemDoPrefixoPorCaminhoComPontos(t *testing.T) {
	service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
	request := writingFromPanel(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards/../../../../../auth/session", nil))

	response := boardThrough(service, request)

	if response.StatusCode == http.StatusOK || len(service.calls) != 0 {
		t.Fatalf("o caminho com pontos não deveria chegar ao board: %d, %d chamadas", response.StatusCode, len(service.calls))
	}
}

func TestBoardRoutesRepassamOErroDoBoardComoVeio(t *testing.T) {
	cases := []struct {
		label  string
		method string
		path   string
		status int
		body   string
	}{
		{"limite de WIP", http.MethodPost, "/panel-api/v1/workspaces/ws-1/cards/card-1/moves", http.StatusConflict,
			`{"error":{"code":"column_wip_limit","message":"Em andamento está com 3 de 3 cartões","requestId":"r-1"}}`},
		{"revisão velha", http.MethodPatch, "/panel-api/v1/workspaces/ws-1/cards/card-1", http.StatusPreconditionFailed,
			`{"error":{"code":"precondition_failed","message":"O cartão mudou","requestId":"r-2"}}`},
		{"anexo grande demais", http.MethodPost, "/panel-api/v1/workspaces/ws-1/cards/card-1/attachments", http.StatusRequestEntityTooLarge,
			`{"error":{"code":"attachment_too_large","message":"O anexo passa de 500 KB","requestId":"r-3"}}`},
		{"campos do tipo", http.MethodPatch, "/panel-api/v1/workspaces/ws-1/cards/card-1", http.StatusUnprocessableEntity,
			`{"error":{"code":"invalid_card_fields","message":"Campos inválidos","requestId":"r-4","fields":[{"name":"prazo","message":"Data inválida"}]}}`},
		{"sem permissão", http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards", http.StatusForbidden,
			`{"error":{"code":"forbidden","message":"Sem permissão","requestId":"r-5"}}`},
		{"de outro workspace", http.MethodGet, "/panel-api/v1/workspaces/ws-1/cards/card-9", http.StatusNotFound,
			`{"error":{"code":"not_found","message":"Cartão não encontrado","requestId":"r-6"}}`},
		{"erro interno", http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards/board-1", http.StatusInternalServerError,
			`{"error":{"code":"internal","message":"Erro interno","requestId":"r-7"}}`},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: test.status, Header: jsonHeader(), Body: []byte(test.body)}}

			response := boardThrough(service, writingFromPanel(httptest.NewRequest(test.method, test.path, strings.NewReader(`{}`))))

			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != test.status || string(body) != test.body {
				t.Fatalf("esperava o erro do board como veio, recebido %d %s", response.StatusCode, body)
			}
			if response.Header.Get("Content-Type") != "application/json" {
				t.Fatalf("tipo de conteúdo inesperado: %q", response.Header.Get("Content-Type"))
			}
		})
	}
}

func TestBoardRoutesComOBoardForaDoArRespondem502NoCorpoDoBFF(t *testing.T) {
	internal := errors.New("dial tcp 10.0.0.9:443: connection refused")
	service := &stubRelay{failWith: map[string]error{"token-da-ana": internal}}
	request := signedIn(httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards", nil))
	request.Header.Set("X-Request-Id", "id-do-painel")

	response := boardThrough(service, request)

	body, _ := io.ReadAll(response.Body)
	want := `{"error":{"code":"board_unavailable","message":"Não foi possível falar com o serviço de quadros agora","requestId":"id-do-painel"}}`
	if response.StatusCode != http.StatusBadGateway || strings.TrimSpace(string(body)) != want {
		t.Fatalf("esperava 502 board_unavailable sem o detalhe, recebido %d %s", response.StatusCode, body)
	}
}

func TestBoardTimeoutCobreAPartidaAFrioEFicaAbaixoDoLimiteDaFuncao(t *testing.T) {
	const coldBoardAndAccess = 5500 * time.Millisecond
	const functionTimeout = 29 * time.Second

	if boardTimeout <= coldBoardAndAccess {
		t.Fatalf("o prazo de %s não cobre a partida a frio do board e do access (%s)", boardTimeout, coldBoardAndAccess)
	}
	if worst := boardTimeout + providerTimeout + boardTimeout; worst >= functionTimeout {
		t.Fatalf("chamar, renovar e chamar de novo leva até %s, acima dos %s da função", worst, functionTimeout)
	}
}
