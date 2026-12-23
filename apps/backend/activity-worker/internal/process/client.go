// Package process é o adaptador do serviço process: lê a conexão do workspace
// com o token de máquina do activity-worker (ADR 0054).
package process

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"time"

	"golang.org/x/oauth2"
	"golang.org/x/oauth2/clientcredentials"

	"apps/backend/activity-worker/internal/core"
)

// readScope é o escopo de leitura que o process cobra do client de máquina.
const readScope = "process-platform-services/processes.read"

// WHY: o pedido do token não segue o prazo do chamador; o limite curto mantém
// a conferência dentro dos 7,5 s.
const requestTimeout = 3 * time.Second

const maxResponseBytes = 64 * 1024

type Config struct {
	BaseURL      string
	TokenURL     string
	ClientID     string
	ClientSecret string
	// Transport leva a leitura ao process, já com o token; nil é o padrão.
	Transport http.RoundTripper
}

// Client implementa core.ConnectionCatalog.
type Client struct {
	baseURL string
	http    *http.Client
}

// stayOnHost devolve a resposta de redirecionamento como veio.
//
// WHY: o transporte do oauth2 põe o token em cada salto, inclusive no de outro
// servidor.
func stayOnHost(*http.Request, []*http.Request) error {
	return http.ErrUseLastResponse
}

// New monta o cliente; o token é pedido na primeira leitura e reaproveitado
// até perto de vencer.
func New(config Config) *Client {
	credentials := clientcredentials.Config{
		ClientID:     config.ClientID,
		ClientSecret: config.ClientSecret,
		TokenURL:     config.TokenURL,
		Scopes:       []string{readScope},
		AuthStyle:    oauth2.AuthStyleInHeader,
	}
	tokenContext := context.WithValue(context.Background(), oauth2.HTTPClient, &http.Client{Timeout: requestTimeout, CheckRedirect: stayOnHost})
	return &Client{
		baseURL: strings.TrimSuffix(config.BaseURL, "/"),
		http: &http.Client{
			Timeout:       requestTimeout,
			CheckRedirect: stayOnHost,
			Transport:     &oauth2.Transport{Source: credentials.TokenSource(tokenContext), Base: config.Transport},
		},
	}
}

type connectionDocument struct {
	ConnectionID     string `json:"connectionId"`
	Type             string `json:"type"`
	Destination      string `json:"destination"`
	Capacity         int    `json:"capacity"`
	RatePerMinute    int    `json:"ratePerMinute"`
	AuthHeader       string `json:"authHeader"`
	SecretConfigured bool   `json:"secretConfigured"`
}

var errInvalidID = errors.New("id inválido")

// Connection lê a conexão; found é falso quando o process responde 404.
func (c *Client) Connection(ctx context.Context, workspaceID, connectionID string) (core.Connection, bool, error) {
	for _, id := range []string{workspaceID, connectionID} {
		if id == "" || id == "." || id == ".." {
			return core.Connection{}, false, errInvalidID
		}
	}
	address := c.baseURL + "/v1/workspaces/" + url.PathEscape(workspaceID) + "/connections/" + url.PathEscape(connectionID)
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, address, nil)
	if err != nil {
		return core.Connection{}, false, fmt.Errorf("montar a leitura da conexão: %w", err)
	}
	response, err := c.http.Do(request)
	if err != nil {
		return core.Connection{}, false, fmt.Errorf("ler a conexão: %w", err)
	}
	defer response.Body.Close()
	switch response.StatusCode {
	case http.StatusOK:
		return decodeConnection(response.Body)
	case http.StatusNotFound:
		return core.Connection{}, false, nil
	default:
		return core.Connection{}, false, fmt.Errorf("o process respondeu %d à leitura da conexão", response.StatusCode)
	}
}

func decodeConnection(body io.Reader) (core.Connection, bool, error) {
	var document connectionDocument
	if err := json.NewDecoder(io.LimitReader(body, maxResponseBytes)).Decode(&document); err != nil {
		return core.Connection{}, false, fmt.Errorf("ler o corpo da conexão: %w", err)
	}
	return core.Connection{
		ID:               document.ConnectionID,
		Type:             core.ConnectionType(document.Type),
		Destination:      document.Destination,
		Capacity:         document.Capacity,
		RatePerMinute:    document.RatePerMinute,
		AuthHeader:       document.AuthHeader,
		SecretConfigured: document.SecretConfigured,
	}, true, nil
}
