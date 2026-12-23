package dynamo

import (
	"context"
	"fmt"
	"strconv"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"

	"apps/backend/activity-worker/internal/core"
)

const (
	ratePrefix = "RATE#"
	attrCount  = "count"
)

// WHY: a janela só vale no próprio minuto; o item fica um pouco além dele,
// para o TTL limpar a tabela sem apagar a janela em uso.
const rateRetention = 2 * time.Minute

// Rates implementa core.RateWindow: PK RATE#<workspaceId>#<connectionId>, SK
// o início do minuto em epoch (segundos), count com as chamadas da janela.
type Rates struct {
	client Client
	table  string
}

func NewRates(client Client, table string) *Rates {
	return &Rates{client: client, table: table}
}

// Take soma uma chamada à janela numa escrita condicional, que só passa
// abaixo do limite.
//
// WHY: a retentativa interna do SDK, depois de uma escrita que passou, conta
// a chamada duas vezes; o erro aperta a janela, nunca a abre.
func (r *Rates) Take(ctx context.Context, claim core.RateClaim) (bool, error) {
	return r.take(ctx, ratePrefix+claim.WorkspaceID+"#"+claim.ConnectionID, claim.Window, claim.Limit)
}

func (r *Rates) take(ctx context.Context, partition string, start time.Time, limit int) (bool, error) {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	window := strconv.FormatInt(start.Unix(), 10)
	_, err := r.client.UpdateItem(ctx, &dynamodb.UpdateItemInput{
		TableName:                aws.String(r.table),
		Key:                      key(partition, window),
		UpdateExpression:         aws.String("SET #count = if_not_exists(#count, :zero) + :one, #expiresAt = :expiresAt"),
		ConditionExpression:      aws.String("attribute_not_exists(" + attrPK + ") OR #count < :limit"),
		ExpressionAttributeNames: map[string]string{"#count": attrCount, "#expiresAt": attrExpiresAt},
		ExpressionAttributeValues: map[string]types.AttributeValue{
			":zero":      numberValue(0),
			":one":       numberValue(1),
			":limit":     numberValue(limit),
			":expiresAt": epochValue(start.Add(rateRetention)),
		},
	})
	if conditionFailed(err) {
		return false, nil
	}
	if err != nil {
		return false, fmt.Errorf("contar a chamada na janela %s: %w", window, err)
	}
	return true, nil
}

func numberValue(value int) *types.AttributeValueMemberN {
	return &types.AttributeValueMemberN{Value: strconv.Itoa(value)}
}
