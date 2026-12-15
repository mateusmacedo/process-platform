// Package changes é o adaptador do registro de mudanças de um dono (board, run
// ou task): lê GET /v1/workspaces/{workspaceId}/changes com o access token de
// quem está logado (ADR 0045).
package changes

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"

	"apps/backend/backoffice-bff/internal/core"
)

const cursorExpiredCode = "changes_cursor_expired"

// WHY: a página vem de outro serviço; o teto impede que um corpo fora do
// esperado ocupe a memória de cada conexão do canal.
const maxPageBytes = 1 << 20

// NOTE: do corpo de erro só se lê o `code`.
const maxErrorBytes = 64 << 10

type Client struct {
	baseURL string
	http    *http.Client
}

// NOTE: o prazo da consulta é o do http.Client recebido.
func NewClient(baseURL string, client *http.Client) *Client {
	return &Client{baseURL: strings.TrimSuffix(baseURL, "/"), http: client}
}

type pageResponse struct {
	Items   []itemResponse `json:"items"`
	Cursor  string         `json:"cursor"`
	HasMore bool           `json:"hasMore"`
}

type itemResponse struct {
	Resource resourceResponse `json:"resource"`
	Scope    scopeResponse    `json:"scope"`
}

type resourceResponse struct {
	Type     string `json:"type"`
	ID       string `json:"id"`
	Revision int64  `json:"revision"`
}

type scopeResponse struct {
	BoardID string `json:"boardId"`
	CardID  string `json:"cardId"`
	RunID   string `json:"runId"`
	TaskID  string `json:"taskId"`
}

type errorResponse struct {
	Error struct {
		Code string `json:"code"`
	} `json:"error"`
}

// ChangesAfter lê a página do registro depois do cursor; sem cursor, o dono
// devolve só o cursor do fim do registro agora.
func (c *Client) ChangesAfter(ctx context.Context, accessToken, workspaceID, after string) (core.ChangePage, error) {
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, c.endpoint(workspaceID, after), nil)
	if err != nil {
		return core.ChangePage{}, fmt.Errorf("montar a consulta ao registro de mudanças: %w", err)
	}
	request.Header.Set("Authorization", "Bearer "+accessToken)
	request.Header.Set("Accept", "application/json")

	response, err := c.http.Do(request)
	if err != nil {
		return core.ChangePage{}, fmt.Errorf("consultar o registro de mudanças: %w", err)
	}
	defer response.Body.Close()

	switch response.StatusCode {
	case http.StatusOK:
		return decodePage(response.Body)
	case http.StatusUnauthorized:
		return core.ChangePage{}, core.ErrUnauthenticated
	case http.StatusForbidden:
		return core.ChangePage{}, core.ErrChangesForbidden
	case http.StatusGone:
		if errorCode(response.Body) == cursorExpiredCode {
			return core.ChangePage{}, core.ErrChangesCursorExpired
		}
	}
	return core.ChangePage{}, fmt.Errorf("o registro de mudanças respondeu %d", response.StatusCode)
}

func (c *Client) endpoint(workspaceID, after string) string {
	endpoint := c.baseURL + "/v1/workspaces/" + url.PathEscape(workspaceID) + "/changes"
	if after == "" {
		return endpoint
	}
	return endpoint + "?" + url.Values{"after": {after}}.Encode()
}

// WHY: sem cursor, a conexão perderia a posição no registro; a página vazia de
// cursor é tratada como falha do dono, e não como fim.
func decodePage(body io.Reader) (core.ChangePage, error) {
	var page pageResponse
	if err := json.NewDecoder(io.LimitReader(body, maxPageBytes)).Decode(&page); err != nil {
		return core.ChangePage{}, fmt.Errorf("ler a página do registro de mudanças: %w", err)
	}
	if page.Cursor == "" {
		return core.ChangePage{}, errors.New("a página do registro de mudanças veio sem cursor")
	}
	return core.ChangePage{Changes: changesOf(page.Items), Cursor: page.Cursor, HasMore: page.HasMore}, nil
}

func changesOf(items []itemResponse) []core.Change {
	changes := make([]core.Change, 0, len(items))
	for _, item := range items {
		changes = append(changes, core.Change{
			Resource: core.ChangedResource{Type: item.Resource.Type, ID: item.Resource.ID, Revision: item.Resource.Revision},
			Scope: core.ChangeScope{
				BoardID: item.Scope.BoardID,
				CardID:  item.Scope.CardID,
				RunID:   item.Scope.RunID,
				TaskID:  item.Scope.TaskID,
			},
		})
	}
	return changes
}

// NOTE: corpo ilegível vira code vazio, que não é o do cursor vencido.
func errorCode(body io.Reader) string {
	var reply errorResponse
	if err := json.NewDecoder(io.LimitReader(body, maxErrorBytes)).Decode(&reply); err != nil {
		return ""
	}
	return reply.Error.Code
}
