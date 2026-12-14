// Package dynamo é o adaptador da tabela própria do worker no DynamoDB
// (Terraform, L2; nome no SSM activity-worker/table/name): o registro de
// efeito e as vagas por conexão, com escrita condicional.
package dynamo

import (
	"context"
	"errors"
	"strconv"
	"time"

	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"
)

// Client é o recorte do cliente do DynamoDB que o adaptador usa.
type Client interface {
	GetItem(ctx context.Context, input *dynamodb.GetItemInput, options ...func(*dynamodb.Options)) (*dynamodb.GetItemOutput, error)
	PutItem(ctx context.Context, input *dynamodb.PutItemInput, options ...func(*dynamodb.Options)) (*dynamodb.PutItemOutput, error)
	UpdateItem(ctx context.Context, input *dynamodb.UpdateItemInput, options ...func(*dynamodb.Options)) (*dynamodb.UpdateItemOutput, error)
	DeleteItem(ctx context.Context, input *dynamodb.DeleteItemInput, options ...func(*dynamodb.Options)) (*dynamodb.DeleteItemOutput, error)
}

const (
	attrPK        = "PK"
	attrSK        = "SK"
	attrExpiresAt = "expiresAt"
)

// WHY: a chamada ao DynamoDB tem prazo próprio, abaixo do prazo da
// atividade, para uma tabela lenta virar falha transitória e não segurar a
// execução inteira.
const callTimeout = 5 * time.Second

func stringValue(value string) *types.AttributeValueMemberS {
	return &types.AttributeValueMemberS{Value: value}
}

func epochValue(at time.Time) *types.AttributeValueMemberN {
	return &types.AttributeValueMemberN{Value: strconv.FormatInt(at.Unix(), 10)}
}

func key(pk, sk string) map[string]types.AttributeValue {
	return map[string]types.AttributeValue{attrPK: stringValue(pk), attrSK: stringValue(sk)}
}

func conditionFailed(err error) bool {
	var failed *types.ConditionalCheckFailedException
	return errors.As(err, &failed)
}

func withTimeout(ctx context.Context) (context.Context, context.CancelFunc) {
	return context.WithTimeout(ctx, callTimeout)
}
