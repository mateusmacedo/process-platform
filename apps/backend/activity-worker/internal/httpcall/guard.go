package httpcall

import (
	"context"
	"errors"
	"net"
	"net/http"
	"strings"
	"time"

	"github.com/doyensec/safeurl"

	"apps/backend/activity-worker/internal/core"
)

// WHY: fora do ambiente local, só HTTP e HTTPS nas portas padrão; outra porta
// pública abre ataque entre protocolos (SMTP, Redis) com o IP do worker.
var allowedPorts = []int{80, 443}

const dialTimeout = 10 * time.Second

type dialFunc func(ctx context.Context, network, address string) (net.Conn, error)

// newGuardedClient monta o cliente que só chama destino público: a safeurl
// confere a porta e o IP já resolvido, contra as faixas reservadas da IANA, no
// Control do net.Dialer, imediatamente antes do connect.
//
// WHY: conferir o nome antes de resolver não basta: um nome público pode
// resolver para 127.0.0.1 (ou mudar entre a conferência e a conexão). A
// safeurl troca o DialContext do transporte por um sem prazo próprio; o
// envoltório devolve o prazo de discagem e o desvio da lista local.
//
// NOTE: a safeurl monta sempre um *http.Transport, clonado do recebido, com
// os demais campos (cabeçalho, TLS, proxy) intactos.
func newGuardedClient(transport *http.Transport, allowlist []string) *safeurl.WrappedClient {
	config := safeurl.GetConfigBuilder().
		SetAllowedSchemes("http", "https").
		SetAllowedPorts(allowedPorts...).
		EnableIPv6(true).
		SetCheckRedirect(keepRedirectResponse).
		SetTransport(transport).
		Build()
	client := safeurl.Client(config)
	guarded := client.Client.Transport.(*http.Transport)
	guarded.DialContext = newDialer(allowlist, guarded.DialContext).DialContext
	return client
}

// keepRedirectResponse devolve o 3xx como resposta, sem seguir: o destino do
// redirecionamento poderia ser interno.
func keepRedirectResponse(*http.Request, []*http.Request) error {
	return http.ErrUseLastResponse
}

// dialer escolhe a discagem pelo host:porta pedido, antes da resolução: o da
// lista local disca sem a conferência de faixas; o resto passa pela safeurl.
// A lista só existe no ambiente local.
type dialer struct {
	allowlist map[string]bool
	open      dialFunc
	guarded   dialFunc
}

func newDialer(allowlist []string, guarded dialFunc) *dialer {
	allowed := make(map[string]bool, len(allowlist))
	for _, entry := range allowlist {
		allowed[strings.ToLower(entry)] = true
	}
	return &dialer{
		allowlist: allowed,
		open:      (&net.Dialer{Timeout: dialTimeout}).DialContext,
		guarded:   guarded,
	}
}

func (d *dialer) DialContext(ctx context.Context, network, address string) (net.Conn, error) {
	if d.allowlist[strings.ToLower(address)] {
		return d.open(ctx, network, address)
	}
	ctx, cancel := context.WithTimeout(ctx, dialTimeout)
	defer cancel()
	return d.guarded(ctx, network, address)
}

// blockedFailure traduz a recusa da safeurl, que acontece antes de a chamada
// sair, em falha definitiva; nil quando o erro não é recusa de destino.
func blockedFailure(err error) *core.CallError {
	switch {
	case errors.As(err, new(*safeurl.AllowedPortError)):
		return refused(codeDestinationBlocked, "O destino da conexão usa uma porta que o worker não chama (só 80 e 443).", err)
	case errors.As(err, new(*safeurl.AllowedIPError)),
		errors.As(err, new(*safeurl.IPv6BlockedError)),
		errors.As(err, new(*safeurl.InvalidHostError)):
		return refused(codeDestinationBlocked, "O destino da conexão aponta para um endereço interno, que o worker não chama.", err)
	case errors.As(err, new(*safeurl.AllowedSchemeError)),
		errors.As(err, new(*safeurl.SendingCredentialsBlockedError)):
		return refused(codeInvalidDestination, invalidDestinationMessage, err)
	default:
		return nil
	}
}
