// Package access é o adaptador da API de autorização (o serviço access): chama
// GET /me com o access token de quem está logado.
package access

import (
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"strings"

	"apps/backend/backoffice-bff/internal/core"
)

const mePath = "/me"

// WHY: a identidade que o provedor não conhece mais é uma sessão que acabou, como
// a do token recusado: a renovação é tentada, e a pessoa volta para /entrar.
var refusals = map[string]error{
	"person_inactive":    core.ErrPersonInactive,
	"identity_not_found": core.ErrUnauthenticated,
}

// WHY: a resposta vem de outro serviço; o teto impede que um corpo fora do
// esperado ocupe a memória da função.
const maxBodyBytes = 1 << 20

type Client struct {
	baseURL string
	http    *http.Client
}

// NOTE: o prazo da chamada é o do http.Client recebido.
func NewClient(baseURL string, client *http.Client) *Client {
	return &Client{baseURL: strings.TrimSuffix(baseURL, "/"), http: client}
}

type meResponse struct {
	ID                 string              `json:"id"`
	PlatformAdmin      bool                `json:"platformAdmin"`
	Workspaces         []workspaceResponse `json:"workspaces"`
	RecentWorkspaceIDs []string            `json:"recentWorkspaceIds"`
}

type workspaceResponse struct {
	ID          string   `json:"id"`
	Name        string   `json:"name"`
	Permissions []string `json:"permissions"`
}

// Of lê de GET /me o ID interno da pessoa, se ela administra a plataforma, os
// workspaces que ela pode usar, com as permissões de cada um, e os últimos que
// ela abriu.
//
// WHY: quem decide a lista é o access: ele já devolve em /me todos os
// workspaces para quem administra a plataforma. O BFF só repassa, sem juntar
// nem completar a lista (rule services-bff).
func (c *Client) Of(ctx context.Context, accessToken string) (core.Authorization, error) {
	if accessToken == "" {
		return core.Authorization{}, core.ErrUnauthenticated
	}
	var me meResponse
	if err := c.get(ctx, accessToken, mePath, &me); err != nil {
		return core.Authorization{}, err
	}
	return core.Authorization{
		PersonID:           me.ID,
		PlatformAdmin:      me.PlatformAdmin,
		Workspaces:         accessOf(me.Workspaces),
		RecentWorkspaceIDs: me.RecentWorkspaceIDs,
	}, nil
}

// NOTE: o 401 vira core.ErrUnauthenticated, e a recusa com um dos códigos de
// refusals, o erro dela; qualquer outra é falha. into recebe o corpo do 200.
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
	case http.StatusForbidden, http.StatusNotFound:
		return refusal(response, path)
	default:
		return fmt.Errorf("o access respondeu %d em %s", response.StatusCode, path)
	}
}

type errorResponse struct {
	Error struct {
		Code string `json:"code"`
	} `json:"error"`
}

func refusal(response *http.Response, path string) error {
	var failure errorResponse
	if err := decode(response.Body, &failure); err == nil {
		if known, found := refusals[failure.Error.Code]; found {
			return known
		}
	}
	return fmt.Errorf("o access respondeu %d em %s", response.StatusCode, path)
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
