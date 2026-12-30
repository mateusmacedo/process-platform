package machineauth

import (
	"context"
	"crypto/rand"
	"crypto/rsa"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"

	"github.com/go-jose/go-jose/v4"
)

const issuer = "https://issuer.example.com/pool"

type signing struct {
	key    *rsa.PrivateKey
	server *httptest.Server
}

func newSigning(t *testing.T) signing {
	t.Helper()
	key, err := rsa.GenerateKey(rand.Reader, 2048)
	if err != nil {
		t.Fatalf("chave: %v", err)
	}
	set := jose.JSONWebKeySet{Keys: []jose.JSONWebKey{{Key: &key.PublicKey, KeyID: "k1", Algorithm: string(jose.RS256), Use: "sig"}}}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		_ = json.NewEncoder(w).Encode(set)
	}))
	t.Cleanup(server.Close)
	return signing{key: key, server: server}
}

func (s signing) token(t *testing.T, changes map[string]any) string {
	t.Helper()
	payload := map[string]any{
		"iss":       issuer,
		"exp":       time.Now().Add(time.Hour).Unix(),
		"token_use": "access",
		"client_id": "task",
		"scope":     CheckScope,
	}
	for name, value := range changes {
		payload[name] = value
	}
	signer, err := jose.NewSigner(jose.SigningKey{Algorithm: jose.RS256, Key: jose.JSONWebKey{Key: s.key, KeyID: "k1"}}, nil)
	if err != nil {
		t.Fatalf("assinador: %v", err)
	}
	content, err := json.Marshal(payload)
	if err != nil {
		t.Fatalf("claims: %v", err)
	}
	signed, err := signer.Sign(content)
	if err != nil {
		t.Fatalf("assinar: %v", err)
	}
	compact, err := signed.CompactSerialize()
	if err != nil {
		t.Fatalf("serializar: %v", err)
	}
	return compact
}

func (s signing) verifier() *Verifier {
	return New(Config{Issuer: issuer, JWKSURL: s.server.URL, TaskClientID: "task", RunClientID: "run"})
}

func TestVerifyDizQualServicoChamou(t *testing.T) {
	keys := newSigning(t)
	verifier := keys.verifier()

	for client, want := range map[string]Caller{"task": CallerTask, "run": CallerRun} {
		t.Run(client, func(t *testing.T) {
			caller, err := verifier.Verify(context.Background(), keys.token(t, map[string]any{"client_id": client}))

			if err != nil || caller != want {
				t.Fatalf("caller = %q, err = %v", caller, err)
			}
		})
	}
}

func TestVerifyRecusa(t *testing.T) {
	keys := newSigning(t)
	other := newSigning(t)
	cases := map[string]struct {
		token string
		want  error
	}{
		"texto":           {"abc", ErrUnauthenticated},
		"vencido":         {keys.token(t, map[string]any{"exp": time.Now().Add(-time.Hour).Unix()}), ErrUnauthenticated},
		"outro emissor":   {keys.token(t, map[string]any{"iss": "https://outro"}), ErrUnauthenticated},
		"outra chave":     {other.token(t, nil), ErrUnauthenticated},
		"id token":        {keys.token(t, map[string]any{"token_use": "id"}), ErrUnauthenticated},
		"claim sem forma": {keys.token(t, map[string]any{"scope": 1}), ErrUnauthenticated},
		"token de pessoa": {keys.token(t, map[string]any{"client_id": "backoffice", "scope": "openid"}), ErrForbidden},
		"outro cliente":   {keys.token(t, map[string]any{"client_id": "worker"}), ErrForbidden},
		"sem cliente":     {keys.token(t, map[string]any{"client_id": ""}), ErrForbidden},
		"sem o escopo":    {keys.token(t, map[string]any{"scope": "process-platform-services/processes.read"}), ErrForbidden},
	}
	verifier := keys.verifier()
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			if caller, err := verifier.Verify(context.Background(), c.token); !errors.Is(err, c.want) || caller != "" {
				t.Fatalf("caller = %q, err = %v, quero %v", caller, err, c.want)
			}
		})
	}
}

func TestVerifySeparaOProvedorForaDoAr(t *testing.T) {
	keys := newSigning(t)
	token := keys.token(t, nil)
	broken := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusBadGateway)
	}))
	t.Cleanup(broken.Close)
	gone := httptest.NewServer(http.NotFoundHandler())
	gone.Close()
	for name, address := range map[string]string{"erro do provedor": broken.URL, "sem conexão": gone.URL} {
		t.Run(name, func(t *testing.T) {
			verifier := New(Config{Issuer: issuer, JWKSURL: address, TaskClientID: "task", RunClientID: "run"})

			if _, err := verifier.Verify(context.Background(), token); !errors.Is(err, ErrKeysUnavailable) {
				t.Fatalf("err = %v", err)
			}
		})
	}
}
