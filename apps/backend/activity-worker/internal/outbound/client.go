// Package outbound é a saída HTTP dos conectores para o destino da conexão do
// espaço: recusa destino na rede interna (SSRF, ADR 0044), põe na chamada o
// segredo e a idempotência que a conexão declara e classifica a falha pelo que
// se sabe do efeito.
package outbound

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"io"
	"maps"
	"net/http"
	"net/http/httptrace"
	"strings"
	"sync/atomic"
	"time"

	"github.com/doyensec/safeurl"

	"apps/backend/activity-worker/internal/core"
)

// SecretReader lê o segredo da conexão (o adaptador do Secrets Manager);
// found é false quando o segredo não existe.
type SecretReader interface {
	ConnectionSecret(ctx context.Context, workspaceID, connectionID string) (value string, found bool, err error)
}

// Options configura o cliente; PrivateAllowlist só existe no ambiente local.
type Options struct {
	PrivateAllowlist []string
}

// UserAgent identifica a plataforma para o destino.
const UserAgent = "process-platform-activity-worker"

const (
	maxHeaderBytes      = 64 * 1024
	tlsHandshakeTimeout = 10 * time.Second
	idleConnTimeout     = 90 * time.Second
)

// WHY: a espera pelo cabeçalho fica abaixo dos 27 s que sobram do prazo de
// 30 s do http.request.v1 depois da margem do núcleo; versão com prazo maior
// precisa rever este valor. O ctx continua cortando a chamada no prazo dela.
const responseHeaderTimeout = 20 * time.Second

// Client faz as chamadas ao destino das conexões. O prazo de cada uma vem do
// ctx, que o núcleo limita ao prazo da atividade.
type Client struct {
	http    *safeurl.WrappedClient
	secrets SecretReader
}

// New cria o cliente HTTP, reaproveitado entre as chamadas e os conectores.
//
// WHY: sem proxy do ambiente (o proxy discaria no lugar da conferência de
// destino) e sem seguir redirecionamento (um 3xx poderia levar a um destino
// interno); o 3xx volta como resposta. O teto do cabeçalho impede que um
// destino hostil ocupe a memória da réplica com os 10 MiB que o net/http
// aceita por padrão.
func New(secretReader SecretReader, options Options) *Client {
	transport := &http.Transport{
		Proxy:                  nil,
		ForceAttemptHTTP2:      true,
		TLSHandshakeTimeout:    tlsHandshakeTimeout,
		ResponseHeaderTimeout:  responseHeaderTimeout,
		MaxResponseHeaderBytes: maxHeaderBytes,
		IdleConnTimeout:        idleConnTimeout,
	}
	return &Client{
		http:    newGuardedClient(transport, options.PrivateAllowlist),
		secrets: secretReader,
	}
}

// Call é a requisição que um conector monta. O endereço dela sai da função
// Target, que o mantém dentro do destino da conexão.
type Call struct {
	Method      string
	Target      string
	Body        string
	ContentType string
	Headers     http.Header
}

// Send faz a chamada com o segredo e a idempotência da conexão do pedido e
// devolve a resposta, que quem chama fecha; a falha volta como
// *core.CallError.
func (c *Client) Send(ctx context.Context, request core.Request, call Call) (*http.Response, error) {
	httpRequest, err := c.newRequest(ctx, request, call)
	if err != nil {
		return nil, err
	}
	return c.Exchange(httpRequest)
}

func (c *Client) newRequest(ctx context.Context, request core.Request, call Call) (*http.Request, error) {
	var body io.Reader
	if call.Body != "" {
		body = strings.NewReader(call.Body)
	}
	httpRequest, err := http.NewRequestWithContext(ctx, call.Method, call.Target, body)
	if err != nil {
		return nil, Refused(CodeInvalidInput, "Não foi possível montar a requisição HTTP.", WithoutURL(err))
	}
	httpRequest.Header.Set("User-Agent", UserAgent)
	maps.Copy(httpRequest.Header, call.Headers)
	if call.ContentType != "" {
		httpRequest.Header.Set("Content-Type", call.ContentType)
	}
	connection := request.Connection
	if connection.IdempotencyHeader != "" {
		httpRequest.Header.Set(connection.IdempotencyHeader, idempotencyKey(request.EffectKey))
	}
	if connection.AuthHeader != "" && connection.SecretConfigured {
		secret, err := c.Secret(ctx, request.WorkspaceID, connection.ID)
		if err != nil {
			return nil, err
		}
		httpRequest.Header.Set(connection.AuthHeader, secret)
	}
	return httpRequest, nil
}

// idempotencyKey é o SHA-256 (hex) da effectKey: estável entre as tentativas
// da mesma chave e opaco para o terceiro.
//
// WHY: a effectKey crua entrega ao destino os identificadores internos do
// espaço, da execução e da ativação.
func idempotencyKey(effectKey string) string {
	sum := sha256.Sum256([]byte(effectKey))
	return hex.EncodeToString(sum[:])
}

// Secret lê o segredo da conexão, já conferido como valor de cabeçalho.
func (c *Client) Secret(ctx context.Context, workspaceID, connectionID string) (string, error) {
	secret, found, err := c.secrets.ConnectionSecret(ctx, workspaceID, connectionID)
	if err != nil {
		return "", NotSent(CodeSecretUnavailable, "O segredo da conexão está indisponível.", err)
	}
	if !found {
		return "", Refused(CodeSecretMissing, "A conexão está sem o segredo configurado.", nil)
	}
	if strings.ContainsAny(secret, "\r\n\x00") {
		return "", Refused(CodeInvalidConnection, "O segredo da conexão não cabe num cabeçalho HTTP.", nil)
	}
	return secret, nil
}

// Exchange envia a requisição pronta e devolve a resposta, que quem chama
// fecha; a falha sem resposta já volta classificada. Ela registra se a conexão
// chegou a ser obtida, o limite a partir do qual a chamada pode ter saído.
func (c *Client) Exchange(httpRequest *http.Request) (*http.Response, error) {
	var mayHaveSent atomic.Bool
	trace := &httptrace.ClientTrace{GotConn: func(httptrace.GotConnInfo) { mayHaveSent.Store(true) }}
	httpRequest = httpRequest.WithContext(httptrace.WithClientTrace(httpRequest.Context(), trace))

	response, err := c.http.Do(httpRequest)
	if err != nil {
		return nil, transportFailure(err, mayHaveSent.Load())
	}
	return response, nil
}
