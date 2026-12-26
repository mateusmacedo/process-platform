// Package httpcall é o conector da atividade http.request: chama o destino da
// conexão HTTP do espaço, com o segredo e a idempotência que ela declara, e
// recusa destino na rede interna (SSRF, ADR 0044).
package httpcall

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"fmt"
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

// Options configura o conector; PrivateAllowlist só existe no ambiente local.
type Options struct {
	PrivateAllowlist []string
}

const (
	maxBodyBytes        = 64 * 1024
	maxHeaderBytes      = 64 * 1024
	tlsHandshakeTimeout = 10 * time.Second
	idleConnTimeout     = 90 * time.Second
	userAgent           = "process-platform-activity-worker"
)

// WHY: a espera pelo cabeçalho fica abaixo dos 27 s que sobram do prazo de
// 30 s do http.request.v1 depois da margem do núcleo; versão com prazo maior
// precisa rever este valor. O ctx continua cortando a chamada no prazo dela.
const responseHeaderTimeout = 20 * time.Second

// Connector implementa core.ActivityHandler para http.request. O prazo da
// chamada vem do ctx, que o núcleo limita ao prazo da atividade.
type Connector struct {
	client  *safeurl.WrappedClient
	secrets SecretReader
}

// New cria o conector com um cliente HTTP reaproveitado entre chamadas.
//
// WHY: sem proxy do ambiente (o proxy discaria no lugar da conferência de
// destino) e sem seguir redirecionamento (um 3xx poderia levar a um destino
// interno); o 3xx volta como resposta. O teto do cabeçalho impede que um
// destino hostil ocupe a memória da réplica com os 10 MiB que o net/http
// aceita por padrão.
func New(secretReader SecretReader, options Options) *Connector {
	transport := &http.Transport{
		Proxy:                  nil,
		ForceAttemptHTTP2:      true,
		TLSHandshakeTimeout:    tlsHandshakeTimeout,
		ResponseHeaderTimeout:  responseHeaderTimeout,
		MaxResponseHeaderBytes: maxHeaderBytes,
		IdleConnTimeout:        idleConnTimeout,
	}
	return &Connector{
		client:  newGuardedClient(transport, options.PrivateAllowlist),
		secrets: secretReader,
	}
}

// Execute faz a chamada e devolve status e corpo; a falha volta como
// *core.CallError.
func (c *Connector) Execute(ctx context.Context, request core.Request) (core.Result, error) {
	parsed, err := parseCall(request)
	if err != nil {
		return core.Result{}, err
	}
	httpRequest, err := c.newRequest(ctx, request, parsed)
	if err != nil {
		return core.Result{}, err
	}
	return c.send(httpRequest)
}

func (c *Connector) newRequest(ctx context.Context, request core.Request, parsed call) (*http.Request, error) {
	var body io.Reader
	if parsed.body != "" {
		body = strings.NewReader(parsed.body)
	}
	httpRequest, err := http.NewRequestWithContext(ctx, parsed.method, parsed.target, body)
	if err != nil {
		return nil, refused(codeInvalidInput, "Não foi possível montar a requisição HTTP.", withoutURL(err))
	}
	httpRequest.Header.Set("User-Agent", userAgent)
	maps.Copy(httpRequest.Header, parsed.headers)
	if parsed.contentType != "" {
		httpRequest.Header.Set("Content-Type", parsed.contentType)
	}
	connection := request.Connection
	if connection.IdempotencyHeader != "" {
		httpRequest.Header.Set(connection.IdempotencyHeader, idempotencyKey(request.EffectKey))
	}
	if connection.AuthHeader != "" && connection.SecretConfigured {
		secret, err := c.secret(ctx, request)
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

func (c *Connector) secret(ctx context.Context, request core.Request) (string, error) {
	secret, found, err := c.secrets.ConnectionSecret(ctx, request.WorkspaceID, request.Connection.ID)
	if err != nil {
		return "", notSent(codeSecretUnavailable, "O segredo da conexão está indisponível.", err)
	}
	if !found {
		return "", refused(codeSecretMissing, "A conexão está sem o segredo configurado.", nil)
	}
	if strings.ContainsAny(secret, "\r\n\x00") {
		return "", refused(codeInvalidConnection, "O segredo da conexão não cabe num cabeçalho HTTP.", nil)
	}
	return secret, nil
}

// send registra se a conexão chegou a ser obtida, o limite a partir do qual a
// chamada pode ter saído.
// exchange envia a requisição e devolve a resposta, que quem chama fecha; a
// falha sem resposta já volta classificada.
func (c *Connector) exchange(httpRequest *http.Request) (*http.Response, error) {
	var mayHaveSent atomic.Bool
	trace := &httptrace.ClientTrace{GotConn: func(httptrace.GotConnInfo) { mayHaveSent.Store(true) }}
	httpRequest = httpRequest.WithContext(httptrace.WithClientTrace(httpRequest.Context(), trace))

	response, err := c.client.Do(httpRequest)
	if err != nil {
		return nil, transportFailure(err, mayHaveSent.Load())
	}
	return response, nil
}

func (c *Connector) send(httpRequest *http.Request) (core.Result, error) {
	response, err := c.exchange(httpRequest)
	if err != nil {
		return core.Result{}, err
	}
	defer response.Body.Close()

	body := readBody(response.Body)
	if failure := statusFailure(response.StatusCode); failure != nil {
		return core.Result{}, failure
	}
	output := map[string]any{"status": response.StatusCode}
	if body != "" {
		output["body"] = body
	}
	return core.Result{Output: output, Effect: core.EffectSummary{Summary: fmt.Sprintf("HTTP %d", response.StatusCode)}}, nil
}

// readBody lê até 64 KiB do corpo.
//
// WHY: o status já chegou quando a leitura do corpo falha, então o efeito é
// conhecido; o que foi lido vale como corpo, em vez de virar efeito incerto.
func readBody(body io.Reader) string {
	content, _ := io.ReadAll(io.LimitReader(body, maxBodyBytes))
	return string(content)
}
