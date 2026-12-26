package outbound

import (
	"testing"

	"apps/backend/activity-worker/internal/core"
)

func TestTargetJuntaOCaminhoAoDestino(t *testing.T) {
	cases := [][3]string{
		{"https://api.exemplo.com", "/", "https://api.exemplo.com/"},
		{"https://api.exemplo.com/base?a=1", "/pedidos?b=2", "https://api.exemplo.com/base/pedidos?a=1&b=2"},
		{"https://api.exemplo.com/v1", "/a%2Fb", "https://api.exemplo.com/v1/a%2Fb"},
	}
	for _, tc := range cases {
		if got, err := Target(tc[0], tc[1]); err != nil || got != tc[2] {
			t.Errorf("Target(%q, %q) = %q, %v", tc[0], tc[1], got, err)
		}
	}
}

func TestEndpointDevolveODestinoComoEsta(t *testing.T) {
	for _, destination := range []string{"https://api.exemplo.com", "https://api.exemplo.com/Estoque.asmx", "https://api.exemplo.com/soap/?wsdl=1&a=%2F"} {
		if got, err := Endpoint(destination); err != nil || got != destination {
			t.Errorf("Endpoint(%q) = %q, %v", destination, got, err)
		}
	}
	for _, destination := range []string{"ftp://api.exemplo.com", "https://", "https://u:p@api.exemplo.com", "https://a b"} {
		_, err := Endpoint(destination)

		requireCallError(t, err, core.CallRefused, CodeInvalidDestination)
	}
}

func TestTargetRecusaOCaminhoQueSaiDoDestino(t *testing.T) {
	cases := []struct{ name, destination, path, code string }{
		{"outro host", "https://api.exemplo.com", "https://interno/x", CodeInvalidInput},
		{"host relativo", "https://api.exemplo.com", "//interno/x", CodeInvalidInput},
		{"sem barra", "https://api.exemplo.com", "pedidos", CodeInvalidInput},
		{"sobe de pasta", "https://api.exemplo.com/base", "/a/../../admin", CodeInvalidInput},
		{"fragmento", "https://api.exemplo.com", "/a#b", CodeInvalidInput},
		{"não é URL", "https://api.exemplo.com", "/%zz", CodeInvalidInput},
		{"outro esquema", "ftp://api.exemplo.com", "/", CodeInvalidDestination},
		{"sem host", "https://", "/", CodeInvalidDestination},
		{"com usuário", "https://u:p@api.exemplo.com", "/", CodeInvalidDestination},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			_, err := Target(tc.destination, tc.path)

			requireCallError(t, err, core.CallRefused, tc.code)
		})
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

func TestValidHeadersConfereOsNomesDaConexao(t *testing.T) {
	cases := map[string]struct {
		connection core.Connection
		want       bool
	}{
		"sem cabeçalho":         {core.Connection{}, true},
		"os dois válidos":       {core.Connection{AuthHeader: "Authorization", IdempotencyHeader: "Idempotency-Key"}, true},
		"segredo inválido":      {core.Connection{AuthHeader: "Nome Ruim"}, false},
		"idempotência inválida": {core.Connection{IdempotencyHeader: "a\r\nb"}, false},
	}
	for name, tc := range cases {
		if got := ValidHeaders(tc.connection); got != tc.want {
			t.Errorf("%s: %v", name, got)
		}
	}
}
