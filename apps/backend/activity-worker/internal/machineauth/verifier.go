// Package machineauth confere o token de máquina de quem chama a conferência:
// a assinatura, o emissor e o prazo pela go-oidc, e o client e o escopo à mão
// (ADR 0054).
package machineauth

import (
	"context"
	"errors"
	"fmt"
	"net/http"
	"slices"
	"strings"
	"time"

	"github.com/coreos/go-oidc/v3/oidc"
)

// CheckScope é o escopo dos clients de máquina do task e do run.
const CheckScope = "process-platform-services/connections.check"

const accessTokenUse = "access"

const keysTimeout = 3 * time.Second

var (
	ErrUnauthenticated = errors.New("unauthenticated")
	ErrForbidden       = errors.New("forbidden")
	// ErrKeysUnavailable diz que o provedor não entregou as chaves: não dá para
	// saber se o token vale.
	ErrKeysUnavailable = errors.New("keys_unavailable")
)

// Caller é o serviço que chamou, pelo nome fixo que vai ao log, e nunca pelo id
// do client.
type Caller string

const (
	CallerTask Caller = "task"
	CallerRun  Caller = "run"
)

type Config struct {
	Issuer       string
	JWKSURL      string
	TaskClientID string
	RunClientID  string
}

type Verifier struct {
	keys    oidc.KeySet
	issuer  string
	callers map[string]Caller
}

// keysTransport transforma a resposta de erro do provedor em falha de leitura,
// como a queda da rede.
type keysTransport struct{}

func (keysTransport) RoundTrip(request *http.Request) (*http.Response, error) {
	response, err := http.DefaultTransport.RoundTrip(request)
	if err != nil {
		return nil, fmt.Errorf("%w: %w", ErrKeysUnavailable, err)
	}
	if response.StatusCode != http.StatusOK {
		_ = response.Body.Close()
		return nil, fmt.Errorf("%w: status %d", ErrKeysUnavailable, response.StatusCode)
	}
	return response, nil
}

// callKeys guarda por que a assinatura de um token não foi conferida.
//
// WHY: a go-oidc troca o erro das chaves por um texto, e quem chama não
// separaria o provedor fora do ar do token falso.
type callKeys struct {
	keys    oidc.KeySet
	failure error
}

func (k *callKeys) VerifySignature(ctx context.Context, jwt string) ([]byte, error) {
	payload, err := k.keys.VerifySignature(ctx, jwt)
	k.failure = err
	return payload, err
}

// New monta a conferência sem chamar o provedor; as chaves são lidas no
// primeiro token e guardadas.
//
// WHY: o access token do Cognito não traz aud, então o client vem do claim
// client_id; e, sem a descoberta, o endereço das chaves pode ser o que a
// função alcança, diferente do emissor.
func New(config Config) *Verifier {
	keysContext := oidc.ClientContext(context.Background(), &http.Client{Timeout: keysTimeout, Transport: keysTransport{}})
	return &Verifier{
		keys:    oidc.NewRemoteKeySet(keysContext, config.JWKSURL),
		issuer:  config.Issuer,
		callers: map[string]Caller{config.TaskClientID: CallerTask, config.RunClientID: CallerRun},
	}
}

type claims struct {
	TokenUse string `json:"token_use"`
	ClientID string `json:"client_id"`
	Scope    string `json:"scope"`
}

// Verify devolve o serviço que chamou, ErrUnauthenticated para o token que não
// vale, ErrForbidden para o token válido de quem não pode conferir e
// ErrKeysUnavailable quando o provedor não responde.
func (v *Verifier) Verify(ctx context.Context, rawToken string) (Caller, error) {
	keys := &callKeys{keys: v.keys}
	token, err := oidc.NewVerifier(v.issuer, keys, &oidc.Config{SkipClientIDCheck: true}).Verify(ctx, rawToken)
	if errors.Is(keys.failure, ErrKeysUnavailable) || errors.Is(keys.failure, context.DeadlineExceeded) {
		return "", fmt.Errorf("%w: %v", ErrKeysUnavailable, err)
	}
	if err != nil {
		return "", fmt.Errorf("%w: %v", ErrUnauthenticated, err)
	}
	var found claims
	if err := token.Claims(&found); err != nil {
		return "", fmt.Errorf("%w: %v", ErrUnauthenticated, err)
	}
	if found.TokenUse != accessTokenUse {
		return "", ErrUnauthenticated
	}
	return v.callerOf(found)
}

func (v *Verifier) callerOf(found claims) (Caller, error) {
	caller, known := v.callers[found.ClientID]
	if !known || found.ClientID == "" || !slices.Contains(strings.Fields(found.Scope), CheckScope) {
		return "", ErrForbidden
	}
	return caller, nil
}
