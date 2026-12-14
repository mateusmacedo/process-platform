package httpcall

import (
	"context"
	"errors"
	"fmt"
	"net"
	"net/netip"
	"strings"
	"syscall"
	"time"
)

var errBlockedDestination = errors.New("destination_blocked")

// errBlockedPort é o destino público numa porta fora de 80 e 443; embrulha o
// errBlockedDestination, porque também é destino que o worker não chama.
var errBlockedPort = fmt.Errorf("%w: port", errBlockedDestination)

// WHY: fora do ambiente local, só HTTP e HTTPS nas portas padrão; outra porta
// pública abre ataque entre protocolos (SMTP, Redis) com o IP do worker.
var allowedPorts = map[string]bool{"80": true, "443": true}

const dialTimeout = 10 * time.Second

// blockedPrefixes completa as faixas que o netip já reconhece (privada,
// loopback, link-local, multicast, não especificado) com as reservadas que
// também levam à rede interna ou a lugar nenhum: "esta rede", CGNAT, IETF,
// TEST-NET, relay 6to4, benchmark, reservada, as traduções de IPv4 em IPv6
// (compatível, SIIT, NAT64 e 6to4), site-local, descarte e documentação.
var blockedPrefixes = []netip.Prefix{
	netip.MustParsePrefix("0.0.0.0/8"),
	netip.MustParsePrefix("100.64.0.0/10"),
	netip.MustParsePrefix("192.0.0.0/24"),
	netip.MustParsePrefix("192.0.2.0/24"),
	netip.MustParsePrefix("192.88.99.0/24"),
	netip.MustParsePrefix("198.18.0.0/15"),
	netip.MustParsePrefix("198.51.100.0/24"),
	netip.MustParsePrefix("203.0.113.0/24"),
	netip.MustParsePrefix("240.0.0.0/4"),
	netip.MustParsePrefix("::/96"),
	netip.MustParsePrefix("::ffff:0:0:0/96"),
	netip.MustParsePrefix("64:ff9b::/96"),
	netip.MustParsePrefix("64:ff9b:1::/48"),
	netip.MustParsePrefix("100::/64"),
	netip.MustParsePrefix("2001:db8::/32"),
	netip.MustParsePrefix("2002::/16"),
	netip.MustParsePrefix("fec0::/10"),
}

// guard disca para o destino só depois de conferir o endereço resolvido e a
// porta.
//
// WHY: conferir o nome antes de resolver não basta: um nome público pode
// resolver para 127.0.0.1 (ou mudar entre a conferência e a conexão). O
// Control do net.Dialer roda com o IP já resolvido, imediatamente antes do
// connect. A lista de exceções casa o host:porta pedido, antes da resolução,
// e só existe no ambiente local.
type guard struct {
	allowlist map[string]bool
	open      *net.Dialer
	checked   *net.Dialer
}

func newGuard(allowlist []string) *guard {
	allowed := make(map[string]bool, len(allowlist))
	for _, entry := range allowlist {
		allowed[strings.ToLower(entry)] = true
	}
	return &guard{
		allowlist: allowed,
		open:      &net.Dialer{Timeout: dialTimeout},
		checked:   &net.Dialer{Timeout: dialTimeout, Control: refuseInternal},
	}
}

func (g *guard) DialContext(ctx context.Context, network, address string) (net.Conn, error) {
	if g.allowlist[strings.ToLower(address)] {
		return g.open.DialContext(ctx, network, address)
	}
	return g.checked.DialContext(ctx, network, address)
}

// refuseInternal recusa o IP interno antes da porta, para o destino interno
// levar a mensagem de endereço interno em qualquer porta.
func refuseInternal(_, address string, _ syscall.RawConn) error {
	host, port, err := net.SplitHostPort(address)
	if err != nil {
		return fmt.Errorf("%w: %v", errBlockedDestination, err)
	}
	ip, err := netip.ParseAddr(host)
	if err != nil {
		return fmt.Errorf("%w: %v", errBlockedDestination, err)
	}
	if internal(ip) {
		return fmt.Errorf("%w: %s", errBlockedDestination, ip)
	}
	if !allowedPorts[port] {
		return fmt.Errorf("%w %s", errBlockedPort, port)
	}
	return nil
}

func internal(ip netip.Addr) bool {
	ip = ip.WithZone("").Unmap()
	if ip.IsLoopback() || ip.IsPrivate() || ip.IsUnspecified() {
		return true
	}
	if ip.IsLinkLocalUnicast() || ip.IsLinkLocalMulticast() || ip.IsInterfaceLocalMulticast() || ip.IsMulticast() {
		return true
	}
	for _, prefix := range blockedPrefixes {
		if prefix.Contains(ip) {
			return true
		}
	}
	return false
}
