// Package access é o adaptador da API de autorização (o serviço access): chama
// GET /me e GET /workspaces com o access token de quem está logado.
package access

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"strings"
	"sync"

	"apps/services/backoffice-bff/internal/core"
)

const (
	mePath         = "/me"
	workspacesPath = "/workspaces"
)

// WHY: a resposta vem de outro serviço; o teto impede que um corpo fora do
// esperado ocupe a memória da função.
const maxBodyBytes = 1 << 20

type Client struct {
	baseURL string
	http    *http.Client
}

// NOTE: o prazo de cada chamada é o do http.Client recebido.
func NewClient(baseURL string, client *http.Client) *Client {
	return &Client{baseURL: strings.TrimSuffix(baseURL, "/"), http: client}
}

type meResponse struct {
	PlatformAdmin bool `json:"platformAdmin"`
}

type workspaceResponse struct {
	ID          string   `json:"id"`
	Name        string   `json:"name"`
	Permissions []string `json:"permissions"`
}

// Of junta duas respostas do access: /me diz se a pessoa administra a
// plataforma, e /workspaces lista os workspaces que ela pode usar.
//
// WHY: a lista vem de /workspaces, e não de /me, porque /me só traz os
// workspaces de que a pessoa participa, e quem administra a plataforma usa
// todos. Quem decide a lista é o access; o BFF só junta (rule services-bff).
//
// NOTE: as duas chamadas saem juntas, e a falha de uma cancela a outra.
func (c *Client) Of(ctx context.Context, accessToken string) (core.Authorization, error) {
	if accessToken == "" {
		return core.Authorization{}, core.ErrUnauthenticated
	}
	ctx, cancel := context.WithCancel(ctx)
	defer cancel()

	var (
		me            meResponse
		workspaces    []workspaceResponse
		meErr         error
		workspacesErr error
		calls         sync.WaitGroup
	)
	calls.Go(func() {
		meErr = c.get(ctx, accessToken, mePath, &me)
		if meErr != nil {
			cancel()
		}
	})
	calls.Go(func() {
		workspacesErr = c.get(ctx, accessToken, workspacesPath, &workspaces)
		if workspacesErr != nil {
			cancel()
		}
	})
	calls.Wait()

	if err := causeOf(meErr, workspacesErr); err != nil {
		return core.Authorization{}, err
	}
	return core.Authorization{PlatformAdmin: me.PlatformAdmin, Workspaces: accessOf(workspaces)}, nil
}

// WHY: a chamada cancelada pela falha da outra volta com context.Canceled; a
// causa é a falha que não veio do cancelamento. Só quando quem chamou cancelou
// as duas é que o cancelamento é a própria causa.
func causeOf(failures ...error) error {
	var canceled error
	for _, failure := range failures {
		if failure == nil {
			continue
		}
		if !errors.Is(failure, context.Canceled) {
			return failure
		}
		canceled = failure
	}
	return canceled
}

// NOTE: o 401 vira core.ErrUnauthenticated, e into recebe o corpo do 200.
func (c *Client) get(ctx context.Context, accessToken, path string, into any) error {
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, c.baseURL+path, nil)
	if err != nil {
		return fmt.Errorf("montar a chamada ao access: %w", err)
	}
	request.Header.Set("Authorization", "Bearer "+accessToken)
	request.Header.Set("Accept", "application/json")

	response, err := c.http.Do(request)
	if err != nil {
		return fmt.Errorf("chamar o access: %w", err)
	}
	defer response.Body.Close()

	switch response.StatusCode {
	case http.StatusOK:
		return decode(response.Body, into)
	case http.StatusUnauthorized:
		return core.ErrUnauthenticated
	default:
		return fmt.Errorf("o access respondeu %d em %s", response.StatusCode, path)
	}
}

func decode(body io.Reader, into any) error {
	if err := json.NewDecoder(io.LimitReader(body, maxBodyBytes)).Decode(into); err != nil {
		return fmt.Errorf("ler a resposta do access: %w", err)
	}
	return nil
}

func accessOf(workspaces []workspaceResponse) []core.WorkspaceAccess {
	access := make([]core.WorkspaceAccess, 0, len(workspaces))
	for _, workspace := range workspaces {
		access = append(access, core.WorkspaceAccess{
			ID:          workspace.ID,
			Name:        workspace.Name,
			Permissions: workspace.Permissions,
		})
	}
	return access
}
