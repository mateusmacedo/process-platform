package access

import (
	"bytes"
	"context"
	"fmt"
	"io"
	"net/http"

	"apps/services/backoffice-bff/internal/core"
)

// Call é uma chamada do painel traduzida para o access: o caminho e a query já
// sem o prefixo /access do BFF.
type Call struct {
	Method string
	Path   string
	Query  string
	Body   []byte
}

// Reply é a resposta do access como veio, para o BFF repassar o status e o
// `code` de erro ao painel (rule services-bff).
type Reply struct {
	Status      int
	ContentType string
	Body        []byte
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
		return Reply{}, fmt.Errorf("chamar o access: %w", err)
	}
	defer response.Body.Close()

	if response.StatusCode == http.StatusUnauthorized {
		return Reply{}, core.ErrUnauthenticated
	}
	body, err := io.ReadAll(io.LimitReader(response.Body, maxBodyBytes))
	if err != nil {
		return Reply{}, fmt.Errorf("ler a resposta do access: %w", err)
	}
	return Reply{Status: response.StatusCode, ContentType: response.Header.Get("content-type"), Body: body}, nil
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
		return nil, fmt.Errorf("montar a chamada ao access: %w", err)
	}
	request.Header.Set("Authorization", "Bearer "+accessToken)
	request.Header.Set("Accept", "application/json")
	if body != nil {
		request.Header.Set("Content-Type", "application/json")
	}
	return request, nil
}
