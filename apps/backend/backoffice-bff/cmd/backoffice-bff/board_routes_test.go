package main

import (
	"bufio"
	"bytes"
	"context"
	"encoding/base64"
	"errors"
	"io"
	"math/rand/v2"
	"net/http"
	"net/http/httptest"
	"os"
	"regexp"
	"slices"
	"strings"
	"testing"
	"time"

	"github.com/aws/aws-lambda-go/events"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

const boardContractPath = "../../../board/openapi/openapi.yaml"

// NOTE: o teto do anexo no board; em base64, dentro do JSON, o envio tem cerca
// de 683 KB.
const attachmentCeilingBytes = 512000

var (
	contractPathLine   = regexp.MustCompile(`^  (/\S+):$`)
	contractMethodLine = regexp.MustCompile(`^    (get|post|put|patch|delete):$`)
	routeParameter     = regexp.MustCompile(`\{([^}]+)\}`)
)

func boardThrough(service *stubRelay, request *http.Request) *http.Response {
	return serveThrough(boardRelay, service, &stubProvider{}, request)
}

func boardRoutesFor(boardURL string, client *http.Client) relayRoutesFor {
	return func(sessions *core.Sessions, sessionCookies cookies, _ relayer) relayRoutes {
		return boardRelay(sessions, sessionCookies, relay.NewClient(boardURL, forwardingRequestID(client), boardMaxReplyBytes))
	}
}

// receivedByBoard é o que o board falso recebeu do BFF.
type receivedByBoard struct {
	header http.Header
	body   []byte
}

func fakeBoard(t *testing.T, status int, header http.Header, body []byte) (*httptest.Server, *receivedByBoard) {
	t.Helper()
	received := &receivedByBoard{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		received.header = r.Header.Clone()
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

// WHY: bytes fixos, e não do relógio: o teste se repete igual, e bytes
// aleatórios não formam UTF-8 válido, o que obriga a Lambda ao base64.
func binaryFile(size int) []byte {
	file := make([]byte, size)
	_, _ = rand.NewChaCha8([32]byte{7}).Read(file)
	return file
}

func samplePath(pattern string) (method, path string) {
	method, path, _ = strings.Cut(pattern, " ")
	return method, routeParameter.ReplaceAllString(path, "$1-1")
}

func downloadHeader() http.Header {
	return http.Header{
		"Content-Type":           {"application/octet-stream"},
		"Content-Disposition":    {`attachment; filename="nota.bin"; filename*=UTF-8''nota.bin`},
		"X-Content-Type-Options": {"nosniff"},
		"Cache-Control":          {"no-store"},
	}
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

func TestBoardRoutesLevamOsCabecalhosCertosNaIdaENaVolta(t *testing.T) {
	replyHeader := downloadHeader()
	replyHeader.Set("Content-Type", "application/json")
	replyHeader.Set("ETag", `"4"`)
	replyHeader.Set("Set-Cookie", "interno=1")
	replyHeader.Set("X-Request-Id", "id-do-board")
	board, received := fakeBoard(t, http.StatusCreated, replyHeader, []byte(`{"id":"card-1","revision":4}`))
	request := writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/cards/card-1/comments", strings.NewReader(`{"text":"oi"}`)))
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "chave-1")
	request.Header.Set("If-Match", `"3"`)
	request.Header.Set("Authorization", "Bearer do-navegador")
	request.Header.Set("X-Request-Id", "id-do-painel")
	request.Header.Set("Keep-Alive", "timeout=5")
	request.Header.Set("X-Mock-Scenario", "error")

	response := serveThrough(boardRoutesFor(board.URL, board.Client()), &stubRelay{}, &stubProvider{}, request)

	sent := received.header
	if sent.Get("Authorization") != "Bearer token-da-ana" || sent.Get("Idempotency-Key") != "chave-1" ||
		sent.Get("If-Match") != `"3"` || sent.Get("Content-Type") != "application/json" ||
		sent.Get("X-Request-Id") != "id-do-painel" {
		t.Fatalf("o board deveria receber o Bearer da sessão, a chave, a revisão, o tipo e o id: %v", sent)
	}
	if sent.Get("Cookie") != "" || sent.Get("Keep-Alive") != "" || sent.Get("X-Mock-Scenario") != "" {
		t.Fatalf("cookie, cabeçalho de salto e cabeçalho fora da lista não chegam ao board: %v", sent)
	}
	body, _ := io.ReadAll(response.Body)
	if response.StatusCode != http.StatusCreated || string(body) != `{"id":"card-1","revision":4}` {
		t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
	}
	if response.Header.Get("ETag") != `"4"` || response.Header.Get("Content-Type") != "application/json" ||
		response.Header.Get("Cache-Control") != "no-store" || response.Header.Get("X-Request-Id") != "id-do-painel" {
		t.Fatalf("cabeçalhos de volta inesperados: %v", response.Header)
	}
	if len(response.Header.Values("Set-Cookie")) != 0 {
		t.Fatalf("o Set-Cookie do board não volta ao painel: %v", response.Header)
	}
}

func TestBoardRoutesLevamOArquivoBinarioIntactoNoModoContainer(t *testing.T) {
	file := binaryFile(attachmentCeilingBytes)

	t.Run("download", func(t *testing.T) {
		board, received := fakeBoard(t, http.StatusOK, downloadHeader(), file)
		request := signedIn(httptest.NewRequest(http.MethodGet,
			"/panel-api/v1/workspaces/ws-1/cards/card-1/attachments/a-1/content", nil))
		request.Header.Set("Accept", "*/*")

		response := serveThrough(boardRoutesFor(board.URL, board.Client()), &stubRelay{}, &stubProvider{}, request)

		body, _ := io.ReadAll(response.Body)
		if response.StatusCode != http.StatusOK || !bytes.Equal(body, file) {
			t.Fatalf("esperava os %d bytes intactos, recebido %d com %d bytes", len(file), response.StatusCode, len(body))
		}
		if received.header.Get("Accept") != "*/*" {
			t.Fatalf("o board deveria receber o tipo pedido pelo painel: %q", received.header.Get("Accept"))
		}
		for name, values := range downloadHeader() {
			if response.Header.Get(name) != values[0] {
				t.Errorf("o cabeçalho %s deveria voltar como veio: %q", name, response.Header.Get(name))
			}
		}
	})

	t.Run("envio", func(t *testing.T) {
		board, received := fakeBoard(t, http.StatusCreated, nil, nil)
		request := writingFromPanel(httptest.NewRequest(http.MethodPost,
			"/panel-api/v1/workspaces/ws-1/cards/card-1/attachments", bytes.NewReader(file)))
		request.Header.Set("Content-Type", "application/octet-stream")

		response := serveThrough(boardRoutesFor(board.URL, board.Client()), &stubRelay{}, &stubProvider{}, request)

		if response.StatusCode != http.StatusCreated || !bytes.Equal(received.body, file) {
			t.Fatalf("esperava os %d bytes intactos no board, recebido %d com %d bytes", len(file), response.StatusCode, len(received.body))
		}
		if received.header.Get("Content-Type") != "application/octet-stream" {
			t.Fatalf("o board deveria receber o tipo enviado pelo painel: %q", received.header.Get("Content-Type"))
		}
	})
}

func lambdaEvent(method, path string, header map[string]string, body []byte) events.APIGatewayV2HTTPRequest {
	event := events.APIGatewayV2HTTPRequest{
		RawPath: path,
		Headers: header,
		Cookies: []string{accessCookie + "=token-da-ana", refreshCookie + "=refresh-da-ana"},
		RequestContext: events.APIGatewayV2HTTPRequestContext{
			HTTP: events.APIGatewayV2HTTPRequestContextHTTPDescription{Method: method, Path: path},
		},
	}
	if body != nil {
		event.Body = base64.StdEncoding.EncodeToString(body)
		event.IsBase64Encoded = true
	}
	return event
}

func throughLambda(t *testing.T, boardURL string, client *http.Client, event events.APIGatewayV2HTTPRequest) events.APIGatewayV2HTTPResponse {
	t.Helper()
	router := newRelayRouter(&stubProvider{}, boardRoutesFor(boardURL, client), &stubRelay{})
	response, err := httpadapter.NewV2(router).ProxyWithContext(context.Background(), event)
	if err != nil {
		t.Fatalf("erro inesperado do adaptador da Lambda: %v", err)
	}
	return response
}

func lambdaBody(t *testing.T, response events.APIGatewayV2HTTPResponse) []byte {
	t.Helper()
	if !response.IsBase64Encoded {
		return []byte(response.Body)
	}
	body, err := base64.StdEncoding.DecodeString(response.Body)
	if err != nil {
		t.Fatalf("corpo em base64 ilegível: %v", err)
	}
	return body
}

func TestBoardRoutesLevamOArquivoBinarioIntactoNoModoLambda(t *testing.T) {
	file := binaryFile(attachmentCeilingBytes)

	t.Run("download", func(t *testing.T) {
		board, _ := fakeBoard(t, http.StatusOK, downloadHeader(), file)
		event := lambdaEvent(http.MethodGet, "/panel-api/v1/workspaces/ws-1/cards/card-1/attachments/a-1/content",
			map[string]string{"accept": "*/*"}, nil)

		response := throughLambda(t, board.URL, board.Client(), event)

		if response.StatusCode != http.StatusOK || !response.IsBase64Encoded {
			t.Fatalf("esperava 200 em base64, recebido %d (base64 %v)", response.StatusCode, response.IsBase64Encoded)
		}
		if body := lambdaBody(t, response); !bytes.Equal(body, file) {
			t.Fatalf("esperava os %d bytes intactos, recebido %d bytes", len(file), len(body))
		}
		for name, values := range downloadHeader() {
			if response.Headers[name] != values[0] {
				t.Errorf("o cabeçalho %s deveria voltar como veio: %q", name, response.Headers[name])
			}
		}
	})

	t.Run("envio", func(t *testing.T) {
		board, received := fakeBoard(t, http.StatusCreated, nil, nil)
		event := lambdaEvent(http.MethodPost, "/panel-api/v1/workspaces/ws-1/cards/card-1/attachments",
			map[string]string{"content-type": "application/octet-stream", "idempotency-key": "chave-1"}, file)

		response := throughLambda(t, board.URL, board.Client(), event)

		if response.StatusCode != http.StatusCreated || !bytes.Equal(received.body, file) {
			t.Fatalf("esperava os %d bytes intactos no board, recebido %d com %d bytes", len(file), response.StatusCode, len(received.body))
		}
		if received.header.Get("Idempotency-Key") != "chave-1" {
			t.Fatalf("a chave deveria chegar ao board: %v", received.header)
		}
	})

	t.Run("anexo em base64 no JSON", func(t *testing.T) {
		board, received := fakeBoard(t, http.StatusCreated, nil, nil)
		upload := attachmentUpload(file)
		event := lambdaEvent(http.MethodPost, "/panel-api/v1/workspaces/ws-1/cards/card-1/attachments",
			map[string]string{"content-type": "application/json"}, nil)
		event.Body = string(upload)

		response := throughLambda(t, board.URL, board.Client(), event)

		if response.StatusCode != http.StatusCreated || !bytes.Equal(received.body, upload) {
			t.Fatalf("esperava o JSON de %d bytes intacto no board, recebido %d com %d bytes", len(upload), response.StatusCode, len(received.body))
		}
	})
}

func attachmentUpload(file []byte) []byte {
	return []byte(`{"name":"nota.bin","mediaType":"application/octet-stream","content":"` +
		base64.StdEncoding.EncodeToString(file) + `"}`)
}

func TestBoardRoutesAceitamOsMaioresPedidosLegitimos(t *testing.T) {
	cases := map[string]struct {
		path string
		body []byte
	}{
		"anexo no teto, em base64 no JSON": {
			"/panel-api/v1/workspaces/ws-1/cards/card-1/attachments", attachmentUpload(binaryFile(attachmentCeilingBytes)),
		},
		"campo de transição no teto": {
			"/panel-api/v1/workspaces/ws-1/boards/board-1/legacy-bindings",
			[]byte(`{"value":"` + strings.Repeat("a", 256<<10) + `"}`),
		},
	}
	for label, test := range cases {
		t.Run(label, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
			method := http.MethodPost
			if strings.HasSuffix(test.path, "legacy-bindings") {
				method = http.MethodPut
			}

			response := boardThrough(service, writingFromPanel(httptest.NewRequest(method, test.path, bytes.NewReader(test.body))))

			if response.StatusCode != http.StatusOK || len(service.calls) != 1 || !bytes.Equal(service.calls[0].Body, test.body) {
				t.Fatalf("esperava o pedido de %d bytes repassado inteiro, recebido %d", len(test.body), response.StatusCode)
			}
		})
	}
}

func TestBoardRoutesRecusamCorpoAcimaDoTeto(t *testing.T) {
	service := &stubRelay{}
	body := strings.Repeat("a", boardMaxRequestBytes+1)

	response := boardThrough(service, writingFromPanel(httptest.NewRequest(http.MethodPost,
		"/panel-api/v1/workspaces/ws-1/cards/card-1/attachments", strings.NewReader(body))))

	if response.StatusCode != http.StatusRequestEntityTooLarge || errorCode(t, response) != "payload_too_large" {
		t.Fatalf("esperava 413 payload_too_large, recebido %d", response.StatusCode)
	}
	if len(service.calls) != 0 {
		t.Fatal("corpo grande demais não deveria chegar ao board")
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
