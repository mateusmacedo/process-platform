package httpcall

import (
	"errors"
	"net/netip"
	"testing"
)

func TestInternalReconheceAsFaixasDaRedeInterna(t *testing.T) {
	internalAddresses := []string{
		"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0", "0.1.2.3",
		"100.64.0.1", "192.0.0.8", "198.18.0.1", "224.0.0.1", "240.0.0.1", "255.255.255.255",
		"::1", "::", "fe80::1", "fe80::1%eth0", "fc00::1", "fd12::1", "ff02::1", "ff01::1",
		"::ffff:127.0.0.1", "::ffff:10.0.0.1", "64:ff9b::a00:1", "64:ff9b:1::1", "2002:a00:1::1",
		"::7f00:1", "::a00:1", "::ffff:0:7f00:1", "fec0::1", "100::1", "2001:db8::1",
		"192.88.99.1", "192.0.2.1", "198.51.100.1", "203.0.113.1",
	}
	for _, raw := range internalAddresses {
		if !internal(netip.MustParseAddr(raw)) {
			t.Errorf("%s não foi tratado como interno", raw)
		}
	}
	for _, raw := range []string{"8.8.8.8", "93.184.216.34", "2001:4860:4860::8888", "::ffff:8.8.8.8"} {
		if internal(netip.MustParseAddr(raw)) {
			t.Errorf("%s foi tratado como interno", raw)
		}
	}
}

func TestRefuseInternalConfereOEnderecoResolvido(t *testing.T) {
	cases := []struct {
		address string
		blocked bool
		port    bool
	}{
		{address: "93.184.216.34:443"},
		{address: "93.184.216.34:80"},
		{address: "[2001:4860:4860::8888]:443"},
		{address: "127.0.0.1:80", blocked: true},
		{address: "127.0.0.1:25", blocked: true},
		{address: "[::1]:80", blocked: true},
		{address: "sem-porta", blocked: true},
		{address: "nome.exemplo:80", blocked: true},
		{address: "93.184.216.34:25", blocked: true, port: true},
		{address: "93.184.216.34:6379", blocked: true, port: true},
		{address: "[2001:4860:4860::8888]:8443", blocked: true, port: true},
	}
	for _, tc := range cases {
		err := refuseInternal("tcp", tc.address, nil)

		if errors.Is(err, errBlockedDestination) != tc.blocked || errors.Is(err, errBlockedPort) != tc.port {
			t.Errorf("refuseInternal(%q) = %v", tc.address, err)
		}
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
