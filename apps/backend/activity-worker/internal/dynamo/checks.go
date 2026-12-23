package dynamo

import (
	"context"
	"crypto/hmac"
	"crypto/sha256"
	"encoding/hex"
	"fmt"
	"strconv"
	"strings"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"

	"apps/backend/activity-worker/internal/core"
)

const (
	personPrefix = "RATE#PERSON#"
	checkPrefix  = "CHECK#"
	attrVerdict  = "result"
)

// Checks implementa core.CheckCache e core.PersonRate na tabela do worker. O
// cache tem PK CHECK#<workspaceId>#<connectionId> e SK com o HMAC-SHA-256 do
// destino, do caminho e do valor; a taxa por pessoa, PK
// RATE#PERSON#<personId>.
//
// WHY: o valor pode ser um documento de pessoa; sem a chave, quem lê a tabela
// testaria todos os CPFs contra o resumo em segundos.
type Checks struct {
	client    Client
	table     string
	digestKey []byte
	rates     *Rates
}

func NewChecks(client Client, table string, digestKey []byte) *Checks {
	return &Checks{client: client, table: table, digestKey: digestKey, rates: NewRates(client, table)}
}

func (c *Checks) TakePerson(ctx context.Context, claim core.PersonClaim) (bool, error) {
	return c.rates.take(ctx, personPrefix+claim.PersonID, claim.Window, claim.Limit)
}

func (c *Checks) itemKey(cacheKey core.CacheKey) map[string]types.AttributeValue {
	return key(
		checkPrefix+cacheKey.WorkspaceID+"#"+cacheKey.ConnectionID,
		c.digest(cacheKey.Destination, cacheKey.Path, cacheKey.Value),
	)
}

// WHY: a quebra de linha separa as partes sem ambiguidade, porque nenhuma
// delas aceita caractere de controle.
func (c *Checks) digest(parts ...string) string {
	mac := hmac.New(sha256.New, c.digestKey)
	mac.Write([]byte(strings.Join(parts, "\n")))
	return hex.EncodeToString(mac.Sum(nil))
}

// Read devolve o resultado ainda no prazo.
//
// WHY: o TTL do DynamoDB apaga o item vencido com atraso; o prazo é conferido
// aqui.
func (c *Checks) Read(ctx context.Context, cacheKey core.CacheKey, now time.Time) (core.Verdict, bool, error) {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	output, err := c.client.GetItem(ctx, &dynamodb.GetItemInput{TableName: aws.String(c.table), Key: c.itemKey(cacheKey)})
	if err != nil {
		return "", false, fmt.Errorf("ler o resultado guardado: %w", err)
	}
	verdict, okVerdict := output.Item[attrVerdict].(*types.AttributeValueMemberS)
	expiresAt, okExpiry := output.Item[attrExpiresAt].(*types.AttributeValueMemberN)
	if !okVerdict || !okExpiry {
		return "", false, nil
	}
	until, err := strconv.ParseInt(expiresAt.Value, 10, 64)
	if err != nil {
		return "", false, fmt.Errorf("ler o prazo do resultado guardado: %w", err)
	}
	if now.Unix() >= until {
		return "", false, nil
	}
	return core.Verdict(verdict.Value), true, nil
}

func (c *Checks) Write(ctx context.Context, cacheKey core.CacheKey, verdict core.Verdict, until time.Time) error {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	item := c.itemKey(cacheKey)
	item[attrVerdict] = stringValue(string(verdict))
	item[attrExpiresAt] = epochValue(until)
	if _, err := c.client.PutItem(ctx, &dynamodb.PutItemInput{TableName: aws.String(c.table), Item: item}); err != nil {
		return fmt.Errorf("guardar o resultado: %w", err)
	}
	return nil
}
