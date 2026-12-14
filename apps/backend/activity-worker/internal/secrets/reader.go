// Package secrets é o adaptador do Secrets Manager: lê o segredo de uma
// conexão, que o process grava com o nome <prefixo><workspaceId>/<connectionId>
// (ADR 0044). O worker só lê, e só no prefixo das conexões.
package secrets

import (
	"context"
	"errors"
	"fmt"
	"strings"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
	"github.com/aws/aws-sdk-go-v2/service/secretsmanager/types"
)

// Client é o recorte do cliente do Secrets Manager que o adaptador usa.
type Client interface {
	GetSecretValue(ctx context.Context, input *secretsmanager.GetSecretValueInput, options ...func(*secretsmanager.Options)) (*secretsmanager.GetSecretValueOutput, error)
}

const readTimeout = 5 * time.Second

// Reader lê os segredos das conexões. Não guarda o valor entre chamadas.
//
// WHY: sem cache, a troca do segredo no process vale na chamada seguinte; o
// process não tem como invalidar um cache em outro serviço.
type Reader struct {
	client Client
	prefix string
}

func NewReader(client Client, prefix string) *Reader {
	return &Reader{client: client, prefix: prefix}
}

// ConnectionSecret devolve o texto do segredo da conexão; found é false
// quando a conexão diz ter segredo e ele não existe ou está vazio. O erro
// nunca cita o valor.
func (r *Reader) ConnectionSecret(ctx context.Context, workspaceID, connectionID string) (value string, found bool, err error) {
	name, err := r.nameOf(workspaceID, connectionID)
	if err != nil {
		return "", false, err
	}
	ctx, cancel := context.WithTimeout(ctx, readTimeout)
	defer cancel()
	output, err := r.client.GetSecretValue(ctx, &secretsmanager.GetSecretValueInput{SecretId: aws.String(name)})
	var notFound *types.ResourceNotFoundException
	if errors.As(err, &notFound) {
		return "", false, nil
	}
	if err != nil {
		return "", false, fmt.Errorf("ler o segredo da conexão %s: %w", connectionID, err)
	}
	if output.SecretString == nil || *output.SecretString == "" {
		return "", false, nil
	}
	return *output.SecretString, true, nil
}

// nameOf monta o nome do segredo e recusa id que sairia do prefixo da
// conexão, como um com barra.
func (r *Reader) nameOf(workspaceID, connectionID string) (string, error) {
	for _, id := range []string{workspaceID, connectionID} {
		if id == "" || strings.ContainsAny(id, "/\\") || strings.Contains(id, "..") {
			return "", fmt.Errorf("id %q inválido para o nome do segredo", id)
		}
	}
	return r.prefix + workspaceID + "/" + connectionID, nil
}
