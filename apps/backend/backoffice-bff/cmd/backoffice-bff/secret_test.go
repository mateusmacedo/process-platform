package main

import (
	"context"
	"strings"
	"testing"

	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
)

type fakeSecrets struct {
	secretText *string
	err        error
	requested  string
}

func (f *fakeSecrets) GetSecretValue(_ context.Context, input *secretsmanager.GetSecretValueInput, _ ...func(*secretsmanager.Options)) (*secretsmanager.GetSecretValueOutput, error) {
	f.requested = *input.SecretId
	return &secretsmanager.GetSecretValueOutput{SecretString: f.secretText}, f.err
}

func secretWith(text string) *fakeSecrets {
	return &fakeSecrets{secretText: &text}
}

func TestLoadClientSecretLeOSegredoPeloARN(t *testing.T) {
	secrets := secretWith(`{"client_id":"client-1","client_secret":"s3cr3t"}`)

	secret, err := loadClientSecret(context.Background(), secrets, "arn:secret")

	if err != nil || secret != "s3cr3t" {
		t.Fatalf("segredo inesperado: %q, erro %v", secret, err)
	}
	if secrets.requested != "arn:secret" {
		t.Fatalf("ARN pedido inesperado: %q", secrets.requested)
	}
}

func TestLoadClientSecretFalha(t *testing.T) {
	cases := map[string]*fakeSecrets{
		"secrets manager fora do ar": {err: errProviderDown},
		"segredo binário":            {},
		"segredo que não é JSON":     secretWith("s3cr3t-em-texto-puro"),
		"JSON sem client_secret":     secretWith(`{"client_id":"client-1"}`),
	}
	for name, secrets := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := loadClientSecret(context.Background(), secrets, "arn:secret")

			if err == nil {
				t.Fatal("esperava erro")
			}
			if strings.Contains(err.Error(), "s3cr3t") {
				t.Fatalf("o erro vazou o segredo: %v", err)
			}
		})
	}
}
