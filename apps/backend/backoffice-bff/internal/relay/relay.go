// Package relay leva uma chamada do painel a um serviço de domínio com o Bearer
// de quem está logado e devolve a resposta como veio.
package relay

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"regexp"
	"strings"

	"apps/backend/backoffice-bff/internal/core"
)

// Call é uma chamada do painel traduzida para o serviço: o caminho e a query
// já sem o prefixo do BFF.
type Call struct {
	Method string
	Path   string
	Query  string
	Header http.Header
	Body   []byte
}

// Reply é a resposta do serviço como veio, só com os cabeçalhos da lista, para
// o BFF repassar o status e o `code` de erro ao painel (rule services-bff).
type Reply struct {
	Status int
	Header http.Header
	Body   []byte
}

// NOTE: o formato dos códigos de erro dos serviços, o mesmo que o Collector deixa
// passar no log.
var errorCodeFormat = regexp.MustCompile(`^[a-z_]{1,64}$`)

type errorBody struct {
	Error struct {
		Code string `json:"code"`
	} `json:"error"`
}

// ErrorCode devolve o `code` do corpo de erro do serviço, ou vazio quando a
// resposta não é de erro ou não traz um.
//
// WHY: o código vai para o log e para uma medida; o que não tem o formato dele
// fica de fora, para nenhum outro texto do corpo sair por ali.
func (r Reply) ErrorCode() string {
	if r.Status < http.StatusBadRequest {
		return ""
	}
	var body errorBody
	if err := json.Unmarshal(r.Body, &body); err != nil {
		return ""
	}
	if !errorCodeFormat.MatchString(body.Error.Code) {
		return ""
	}
	return body.Error.Code
}

// WHY: lista de permissão, e não de bloqueio: só atravessam o BFF a
// concorrência otimista e a chave de idempotência dos comandos. Cookie,
// Authorization do navegador, cabeçalho de salto (Connection, Keep-Alive,
// Transfer-Encoding) e o resto do que o navegador manda não chegam ao serviço.
var forwardedRequestHeaders = []string{"If-Match", "If-None-Match", "Idempotency-Key"}

// WHY: além do tipo e da revisão, voltam os cabeçalhos do download de um
// arquivo (nome, bloqueio da adivinhação do tipo e cache), que o serviço
// decide; Set-Cookie e os cabeçalhos de salto do serviço não voltam ao painel.
var relayedReplyHeaders = []string{
	"Content-Type",
	"ETag",
	"Content-Disposition",
	"X-Content-Type-Options",
	"Cache-Control",
}

const (
	defaultMediaType  = "application/json"
	acceptHeader      = "Accept"
	contentTypeHeader = "Content-Type"
)

type Client struct {
	baseURL       string
	http          *http.Client
	maxReplyBytes int64
}

// NOTE: o prazo de cada chamada é o do http.Client recebido. A resposta acima
// de maxReplyBytes é falha, e não um corpo cortado que o painel leria pela
// metade.
func NewClient(baseURL string, client *http.Client, maxReplyBytes int64) *Client {
	return &Client{baseURL: strings.TrimSuffix(baseURL, "/"), http: client, maxReplyBytes: maxReplyBytes}
}

// NOTE: o 401 vira core.ErrUnauthenticated, para a sessão renovar o token e
// repetir a chamada; os demais status voltam em Reply.
func (c *Client) Relay(ctx context.Context, accessToken string, call Call) (Reply, error) {
	if accessToken == "" {
		return Reply{}, core.ErrUnauthenticated
	}
	request, err := c.relayRequest(ctx, accessToken, call)
	if err != nil {
		return Reply{}, err
	}

	response, err := c.http.Do(request)
	if err != nil {
		return Reply{}, fmt.Errorf("chamar o serviço: %w", err)
	}
	defer response.Body.Close()

	if response.StatusCode == http.StatusUnauthorized {
		return Reply{}, core.ErrUnauthenticated
	}
	body, err := c.readBody(response.Body)
	if err != nil {
		return Reply{}, err
	}
	return Reply{Status: response.StatusCode, Header: c.replyHeader(response.Header), Body: body}, nil
}

func (c *Client) relayRequest(ctx context.Context, accessToken string, call Call) (*http.Request, error) {
	address := c.baseURL + call.Path
	if call.Query != "" {
		address += "?" + call.Query
	}
	var body io.Reader
	if len(call.Body) > 0 {
		body = bytes.NewReader(call.Body)
	}
	request, err := http.NewRequestWithContext(ctx, call.Method, address, body)
	if err != nil {
		return nil, fmt.Errorf("montar a chamada ao serviço: %w", err)
	}
	request.Header.Set("Authorization", "Bearer "+accessToken)
	request.Header.Set(acceptHeader, headerOrDefault(call.Header, acceptHeader))
	if body != nil {
		request.Header.Set(contentTypeHeader, headerOrDefault(call.Header, contentTypeHeader))
	}
	for _, name := range forwardedRequestHeaders {
		if value := call.Header.Get(name); value != "" {
			request.Header.Set(name, value)
		}
	}
	return request, nil
}

// WHY: o tipo pedido e o tipo enviado são os do painel, para o download de um
// arquivo (`application/octet-stream`) e para o serviço recusar o tipo que
// não aceita; sem eles, vale JSON, o tipo das APIs de domínio.
func headerOrDefault(header http.Header, name string) string {
	if value := header.Get(name); value != "" {
		return value
	}
	return defaultMediaType
}

func (c *Client) readBody(body io.Reader) ([]byte, error) {
	read, err := io.ReadAll(io.LimitReader(body, c.maxReplyBytes+1))
	if err != nil {
		return nil, fmt.Errorf("ler a resposta do serviço: %w", err)
	}
	if int64(len(read)) > c.maxReplyBytes {
		return nil, fmt.Errorf("a resposta do serviço passou de %d bytes", c.maxReplyBytes)
	}
	return read, nil
}

func (c *Client) replyHeader(received http.Header) http.Header {
	header := http.Header{}
	for _, name := range relayedReplyHeaders {
		if value := received.Get(name); value != "" {
			header.Set(name, value)
		}
	}
	if location := c.servicePath(received.Get("Location")); location != "" {
		header.Set("Location", location)
	}
	return header
}

// WHY: o Location absoluto aponta para o endereço interno do serviço, que o
// navegador não alcança e que não deve sair do BFF. Volta só o caminho dentro
// do serviço, que o entrypoint põe sob o prefixo do BFF; o de outra origem é
// descartado.
func (c *Client) servicePath(location string) string {
	path := strings.TrimPrefix(location, c.baseURL)
	if !isLocalPath(path) {
		return ""
	}
	return path
}

// WHY: o navegador lê `//host` e `/\host` como o endereço de outro site.
func isLocalPath(path string) bool {
	return strings.HasPrefix(path, "/") && !strings.HasPrefix(path, "//") && !strings.HasPrefix(path, `/\`)
}
