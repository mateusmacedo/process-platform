package secrets

import (
	"context"
	"errors"
	"strings"
	"testing"

	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
	"github.com/aws/aws-sdk-go-v2/service/secretsmanager/types"
)

const testPrefix = "process-platform/local/process/connections/"

type fakeClient struct {
	names       []string
	value       *string
	err         error
	hadDeadline bool
}

func (f *fakeClient) GetSecretValue(ctx context.Context, input *secretsmanager.GetSecretValueInput, _ ...func(*secretsmanager.Options)) (*secretsmanager.GetSecretValueOutput, error) {
	f.names = append(f.names, *input.SecretId)
	_, f.hadDeadline = ctx.Deadline()
	if f.err != nil {
		return nil, f.err
	}
	return &secretsmanager.GetSecretValueOutput{SecretString: f.value}, nil
}

func text(value string) *string {
	return &value
}

func TestConnectionSecretLeNoPrefixoDaConexao(t *testing.T) {
	client := &fakeClient{value: text("Bearer abc")}

	value, found, err := NewReader(client, testPrefix).ConnectionSecret(context.Background(), "ws", "c1")

	if err != nil || !found || value != "Bearer abc" {
		t.Fatalf("ConnectionSecret = %q, %v, %v", value, found, err)
	}
	if client.names[0] != testPrefix+"ws/c1" || !client.hadDeadline {
		t.Fatalf("nome %q, com prazo %v", client.names[0], client.hadDeadline)
	}
}

func TestConnectionSecretSemSegredo(t *testing.T) {
	cases := map[string]*fakeClient{
		"segredo apagado": {err: &types.ResourceNotFoundException{}},
		"segredo vazio":   {value: text("")},
		"sem texto":       {},
	}
	for name, client := range cases {
		t.Run(name, func(t *testing.T) {
			value, found, err := NewReader(client, testPrefix).ConnectionSecret(context.Background(), "ws", "c1")

			if err != nil || found || value != "" {
				t.Fatalf("ConnectionSecret = %q, %v, %v", value, found, err)
			}
		})
	}
}

func TestConnectionSecretEmbrulhaAFalhaSemCitarOValor(t *testing.T) {
	down := errors.New("serviço indisponível")

	_, _, err := NewReader(&fakeClient{err: down}, testPrefix).ConnectionSecret(context.Background(), "ws", "c1")

	if !errors.Is(err, down) || !strings.Contains(err.Error(), "c1") {
		t.Fatalf("ConnectionSecret = %v", err)
	}
}

func TestConnectionSecretRecusaIdQueSaiDoPrefixo(t *testing.T) {
	for _, ids := range [][2]string{{"", "c1"}, {"ws", ""}, {"ws/../outro", "c1"}, {"ws", "c1/x"}, {"ws", `c1\x`}, {"..", "c1"}} {
		client := &fakeClient{value: text("x")}

		_, _, err := NewReader(client, testPrefix).ConnectionSecret(context.Background(), ids[0], ids[1])

		if err == nil || len(client.names) != 0 {
			t.Fatalf("ids %q aceitos", ids)
		}
	}
}
