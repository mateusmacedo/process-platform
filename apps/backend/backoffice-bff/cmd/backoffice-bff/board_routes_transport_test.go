package main

import (
	"bytes"
	"context"
	"encoding/base64"
	"io"
	"math/rand/v2"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/aws/aws-lambda-go/events"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/relay"
)

// NOTE: o teto do anexo no board; em base64, dentro do JSON, o envio tem cerca
// de 683 KB.
const attachmentCeilingBytes = 512000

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

func downloadHeader() http.Header {
	return http.Header{
		"Content-Type":           {"application/octet-stream"},
		"Content-Disposition":    {`attachment; filename="nota.bin"; filename*=UTF-8''nota.bin`},
		"X-Content-Type-Options": {"nosniff"},
		"Cache-Control":          {"no-store"},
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

func assertLambdaBinaryBody(t *testing.T, response events.APIGatewayV2HTTPResponse, file []byte) {
	t.Helper()
	if response.StatusCode != http.StatusOK || !response.IsBase64Encoded {
		t.Fatalf("esperava 200 em base64, recebido %d (base64 %v)", response.StatusCode, response.IsBase64Encoded)
	}
	if body := lambdaBody(t, response); !bytes.Equal(body, file) {
		t.Fatalf("esperava os %d bytes intactos, recebido %d bytes", len(file), len(body))
	}
}

func assertLambdaHeaders(t *testing.T, response events.APIGatewayV2HTTPResponse, sent http.Header) {
	t.Helper()
	for name, values := range sent {
		if response.Headers[name] != values[0] {
			t.Errorf("o cabeçalho %s deveria voltar como veio: %q", name, response.Headers[name])
		}
	}
}

func TestBoardRoutesLevamOArquivoBinarioIntactoNoModoLambda(t *testing.T) {
	file := binaryFile(attachmentCeilingBytes)

	t.Run("download", func(t *testing.T) {
		board, _ := fakeBoard(t, http.StatusOK, downloadHeader(), file)
		event := lambdaEvent(http.MethodGet, "/panel-api/v1/workspaces/ws-1/cards/card-1/attachments/a-1/content",
			map[string]string{"accept": "*/*"}, nil)

		response := throughLambda(t, board.URL, board.Client(), event)

		assertLambdaBinaryBody(t, response, file)
		assertLambdaHeaders(t, response, downloadHeader())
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
