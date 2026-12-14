package httpcall

import (
	"net"
	"net/url"
	"testing"

	"github.com/doyensec/safeurl"

	"apps/backend/activity-worker/internal/core"
)

func viaClient(err error) error {
	return &url.Error{Op: "Get", URL: "http://api.exemplo.com/", Err: &net.OpError{Op: "dial", Err: err}}
}

func TestTransportFailureNomeQueNaoResolveENomeInternoSaemIguais(t *testing.T) {
	internal := transportFailure(viaClient(&safeurl.AllowedIPError{}), false)
	unresolvable := transportFailure(viaClient(&net.DNSError{Err: "no such host", Name: "api.exemplo.com", IsNotFound: true}), false)
	if internal.Outcome != core.CallRefused || unresolvable.Outcome != internal.Outcome {
		t.Fatalf("desfechos diferentes: interno %v, nome que não resolve %v", internal.Outcome, unresolvable.Outcome)
	}
	if unresolvable.Code != codeDestinationBlocked || unresolvable.Code != internal.Code {
		t.Fatalf("códigos diferentes: interno %q, nome que não resolve %q", internal.Code, unresolvable.Code)
	}
	if unresolvable.Message != internal.Message {
		t.Fatalf("mensagens diferentes: interno %q, nome que não resolve %q", internal.Message, unresolvable.Message)
	}
}

func TestTransportFailureFalhaTemporariaDeDNSNaoEnviouEPodeRepetir(t *testing.T) {
	cases := []struct {
		name string
		err  *net.DNSError
	}{
		{name: "prazo esgotado", err: &net.DNSError{Err: "i/o timeout", Name: "api.exemplo.com", IsTimeout: true, IsTemporary: true}},
		{name: "servidor indisponível", err: &net.DNSError{Err: "server misbehaving", Name: "api.exemplo.com", IsTemporary: true}},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			failure := transportFailure(viaClient(tc.err), false)
			if failure.Outcome != core.CallNotSent || failure.Code != codeUnreachable {
				t.Fatalf("transportFailure = %+v", failure)
			}
		})
	}
}
