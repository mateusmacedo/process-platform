package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
)

type secretReader interface {
	GetSecretValue(ctx context.Context, input *secretsmanager.GetSecretValueInput, options ...func(*secretsmanager.Options)) (*secretsmanager.GetSecretValueOutput, error)
}

type clientCredentials struct {
	ClientSecret string `json:"client_secret"`
}

const secretTimeout = 5 * time.Second

// WHY: o segredo fica no Secrets Manager e só o ARN vem pelo ambiente (ADR
// 0004); em variável de ambiente, ele apareceria na configuração da função.
func loadClientSecret(ctx context.Context, reader secretReader, arn string) (string, error) {
	ctx, cancel := context.WithTimeout(ctx, secretTimeout)
	defer cancel()

	output, err := reader.GetSecretValue(ctx, &secretsmanager.GetSecretValueInput{SecretId: &arn})
	if err != nil {
		return "", fmt.Errorf("ler o segredo do app client: %w", err)
	}
	if output.SecretString == nil {
		return "", errors.New("o segredo do app client não tem texto")
	}
	return clientSecretFrom(*output.SecretString)
}

// WHY: o erro do `json` pode citar um trecho do segredo; ele não é embrulhado,
// para não chegar ao log.
func clientSecretFrom(secretText string) (string, error) {
	var credentials clientCredentials
	if err := json.Unmarshal([]byte(secretText), &credentials); err != nil {
		return "", errors.New("o segredo do app client não é um JSON válido")
	}
	if credentials.ClientSecret == "" {
		return "", errors.New("o segredo do app client não tem client_secret")
	}
	return credentials.ClientSecret, nil
}
