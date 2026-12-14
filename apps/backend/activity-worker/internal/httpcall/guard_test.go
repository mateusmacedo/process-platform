package httpcall

import (
	"context"
	"errors"
	"net"
	"strings"
	"testing"
	"time"

	"github.com/doyensec/safeurl"

	"apps/backend/activity-worker/internal/core"
)

const internalAddressMessage = "endereço interno"

func TestExecuteRecusaDestinoNasFaixasDaRedeInterna(t *testing.T) {
	destinations := []string{
		"http://localhost", "https://localhost", "http://127.0.0.1", "https://[::1]",
		"http://10.1.2.3", "http://172.16.0.1", "http://192.168.1.1", "http://169.254.169.254", "http://[fd00:ec2::254]",
		"http://0.1.2.3", "http://100.64.0.1", "http://192.0.0.8", "http://198.18.0.1", "http://240.0.0.1",
		"http://[fe80::1]", "http://[fc00::1]", "http://[fd12::1]",
		"http://[::ffff:127.0.0.1]", "http://[::ffff:10.0.0.1]", "http://[64:ff9b::a00:1]", "http://[64:ff9b:1::1]",
		"http://[2002:a00:1::1]", "http://[::7f00:1]", "http://[::ffff:0:7f00:1]", "http://[fec0::1]", "http://[100::1]",
		"http://[2001:db8::1]", "http://192.88.99.1", "http://192.0.2.1", "http://198.51.100.1", "http://203.0.113.1",
	}
	connector := New(&fakeSecrets{}, Options{})
	for _, destination := range destinations {
		t.Run(destination, func(t *testing.T) {
			_, err := connector.Execute(context.Background(), requestTo(destination, map[string]any{"method": "GET", "path": "/"}))

			callErr := requireCallError(t, err, core.CallRefused, codeDestinationBlocked)
			if !strings.Contains(callErr.Message, internalAddressMessage) {
				t.Fatalf("recusa sem ser pelo endereço interno: %q (%v)", callErr.Message, err)
			}
		})
	}
}

func recordingDial(used *[]string, name string) dialFunc {
	return func(context.Context, string, string) (net.Conn, error) {
		*used = append(*used, name)
		return nil, nil
	}
}

func TestDialerDesviaDaConferenciaSoOHostPortaDaListaLocal(t *testing.T) {
	var used []string
	dial := newDialer([]string{"Floci:4566"}, recordingDial(&used, "safeurl"))
	dial.open = recordingDial(&used, "lista")

	for _, address := range []string{"floci:4566", "FLOCI:4566", "floci:80", "outro:4566"} {
		_, _ = dial.DialContext(context.Background(), "tcp", address)
	}

	if got := strings.Join(used, ","); got != "lista,lista,safeurl,safeurl" {
		t.Fatalf("discagens %s", got)
	}
}

func TestDialerDaConferenciaTemPrazoDeDiscagem(t *testing.T) {
	var deadline time.Time
	var hasDeadline bool
	dial := newDialer(nil, func(ctx context.Context, _, _ string) (net.Conn, error) {
		deadline, hasDeadline = ctx.Deadline()
		return nil, nil
	})
	before := time.Now()

	_, _ = dial.DialContext(context.Background(), "tcp", "api.exemplo.com:443")

	after := time.Now()
	if !hasDeadline || deadline.Sub(before) < dialTimeout || deadline.Sub(after) > dialTimeout {
		t.Fatalf("prazo %v (tem %v), esperava %v depois da discagem", deadline, hasDeadline, dialTimeout)
	}
}

func TestBlockedFailureTraduzARecusaDaSafeurl(t *testing.T) {
	cases := []struct {
		name    string
		err     error
		code    string
		message string
	}{
		{name: "porta", err: &net.OpError{Op: "dial", Err: &safeurl.AllowedPortError{}}, code: codeDestinationBlocked, message: "porta"},
		{name: "IP reservado", err: &net.OpError{Op: "dial", Err: &safeurl.AllowedIPError{}}, code: codeDestinationBlocked, message: internalAddressMessage},
		{name: "IPv6 desligado", err: &net.OpError{Op: "dial", Err: &safeurl.IPv6BlockedError{}}, code: codeDestinationBlocked, message: internalAddressMessage},
		{name: "endereço que não é IP", err: &net.OpError{Op: "dial", Err: &safeurl.InvalidHostError{}}, code: codeDestinationBlocked, message: internalAddressMessage},
		{name: "esquema", err: &safeurl.AllowedSchemeError{}, code: codeInvalidDestination, message: invalidDestinationMessage},
		{name: "credencial na URL", err: &safeurl.SendingCredentialsBlockedError{}, code: codeInvalidDestination, message: invalidDestinationMessage},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			failure := blockedFailure(tc.err)

			if failure == nil || failure.Outcome != core.CallRefused || failure.Code != tc.code || !strings.Contains(failure.Message, tc.message) {
				t.Fatalf("blockedFailure = %+v", failure)
			}
		})
	}
	if failure := blockedFailure(errors.New("conexão recusada")); failure != nil {
		t.Fatalf("erro de rede virou recusa: %+v", failure)
	}
}

func TestJoinQuerySomaAsQueries(t *testing.T) {
	cases := [][3]string{{"", "", ""}, {"a=1", "", "a=1"}, {"", "b=2", "b=2"}, {"a=1", "b=2", "a=1&b=2"}}
	for _, tc := range cases {
		if got := joinQuery(tc[0], tc[1]); got != tc[2] {
			t.Errorf("joinQuery(%q, %q) = %q", tc[0], tc[1], got)
		}
	}
}
