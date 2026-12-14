package dynamo

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"

	"apps/backend/activity-worker/internal/core"
)

const (
	effectPrefix = "EFFECT#"
	effectSort   = "EFFECT"
	attrState    = "state"
	attrAttempt  = "attempt"
	attrSentAt   = "sentAt"
	attrDoneAt   = "doneAt"
	attrSummary  = "summary"
	attrOutput   = "output"
)

const (
	stateName = "#state"
	sentValue = ":sent"
	stillSent = stateName + " = " + sentValue
)

// WHY: o efeito só decide algo enquanto a mesma chave pode ser repetida
// (minutos, dentro das tentativas do motor); os 30 dias guardam o registro
// para consulta e depois o TTL o apaga.
const effectRetention = 30 * 24 * time.Hour

// Effects implementa core.EffectStore: PK EFFECT#<effectKey>, SK EFFECT.
type Effects struct {
	client Client
	table  string
}

func NewEffects(client Client, table string) *Effects {
	return &Effects{client: client, table: table}
}

func effectItemKey(effectKey string) map[string]types.AttributeValue {
	return key(effectPrefix+effectKey, effectSort)
}

// Read lê com leitura consistente: uma leitura atrasada esconderia o enviado
// de outra tentativa e deixaria a chamada sair duas vezes.
func (e *Effects) Read(ctx context.Context, effectKey string) (core.Effect, error) {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	output, err := e.client.GetItem(ctx, &dynamodb.GetItemInput{
		TableName:      aws.String(e.table),
		Key:            effectItemKey(effectKey),
		ConsistentRead: aws.Bool(true),
	})
	if err != nil {
		return core.Effect{}, fmt.Errorf("ler o efeito: %w", err)
	}
	if len(output.Item) == 0 {
		return core.Effect{Key: effectKey}, nil
	}
	return decodeEffect(effectKey, output.Item)
}

func (e *Effects) MarkSent(ctx context.Context, mark core.SentMark) error {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	item := effectItemKey(mark.Key)
	item[attrState] = stringValue(string(core.EffectSent))
	item[attrAttempt] = stringValue(mark.Attempt)
	item[attrSentAt] = stringValue(mark.At.UTC().Format(time.RFC3339Nano))
	item[attrExpiresAt] = epochValue(mark.At.Add(effectRetention))
	input := &dynamodb.PutItemInput{
		TableName:                aws.String(e.table),
		Item:                     item,
		ConditionExpression:      aws.String("attribute_not_exists(" + attrPK + ") OR (" + stillSent + " AND #attempt = :attempt)"),
		ExpressionAttributeNames: map[string]string{stateName: attrState, "#attempt": attrAttempt},
		ExpressionAttributeValues: map[string]types.AttributeValue{
			sentValue:  stringValue(string(core.EffectSent)),
			":attempt": stringValue(mark.Attempt),
		},
	}
	if mark.AllowResend {
		input.ConditionExpression = aws.String("attribute_not_exists(" + attrPK + ") OR " + stillSent)
		input.ExpressionAttributeNames = map[string]string{stateName: attrState}
		input.ExpressionAttributeValues = map[string]types.AttributeValue{sentValue: stringValue(string(core.EffectSent))}
	}
	_, err := e.client.PutItem(ctx, input)
	if conditionFailed(err) {
		return core.ErrEffectConflict
	}
	if err != nil {
		return fmt.Errorf("gravar o enviado: %w", err)
	}
	return nil
}

// ClearSent apaga o efeito só se ele ainda está enviado; concluído ou ausente
// fica como está.
func (e *Effects) ClearSent(ctx context.Context, effectKey string) error {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	_, err := e.client.DeleteItem(ctx, &dynamodb.DeleteItemInput{
		TableName:                 aws.String(e.table),
		Key:                       effectItemKey(effectKey),
		ConditionExpression:       aws.String(stillSent),
		ExpressionAttributeNames:  map[string]string{stateName: attrState},
		ExpressionAttributeValues: map[string]types.AttributeValue{sentValue: stringValue(string(core.EffectSent))},
	})
	if err != nil && !conditionFailed(err) {
		return fmt.Errorf("desfazer o enviado: %w", err)
	}
	return nil
}

func (e *Effects) MarkDone(ctx context.Context, effectKey string, result core.Result, at time.Time) error {
	output, err := json.Marshal(result.Output)
	if err != nil {
		return fmt.Errorf("codificar a saída: %w", err)
	}
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	_, err = e.client.UpdateItem(ctx, &dynamodb.UpdateItemInput{
		TableName:        aws.String(e.table),
		Key:              effectItemKey(effectKey),
		UpdateExpression: aws.String("SET " + stateName + " = :done, #doneAt = :doneAt, #summary = :summary, #output = :output, #expiresAt = :expiresAt"),
		ExpressionAttributeNames: map[string]string{
			stateName:    attrState,
			"#doneAt":    attrDoneAt,
			"#summary":   attrSummary,
			"#output":    attrOutput,
			"#expiresAt": attrExpiresAt,
		},
		ExpressionAttributeValues: map[string]types.AttributeValue{
			":done":      stringValue(string(core.EffectDone)),
			":doneAt":    stringValue(at.UTC().Format(time.RFC3339Nano)),
			":summary":   stringValue(result.Effect.Summary),
			":output":    stringValue(string(output)),
			":expiresAt": epochValue(at.Add(effectRetention)),
		},
	})
	if err != nil {
		return fmt.Errorf("gravar o concluído: %w", err)
	}
	return nil
}

func decodeEffect(effectKey string, item map[string]types.AttributeValue) (core.Effect, error) {
	effect := core.Effect{
		Key:   effectKey,
		State: core.EffectState(stringAttr(item, attrState)),
		Result: core.Result{
			Effect: core.EffectSummary{Summary: stringAttr(item, attrSummary)},
		},
	}
	var problems []error
	effect.SentAt, problems = timeAttr(item, attrSentAt, problems)
	effect.DoneAt, problems = timeAttr(item, attrDoneAt, problems)
	if raw := stringAttr(item, attrOutput); raw != "" {
		if err := json.Unmarshal([]byte(raw), &effect.Result.Output); err != nil {
			problems = append(problems, fmt.Errorf("output: %w", err))
		}
	}
	if effect.State != core.EffectSent && effect.State != core.EffectDone {
		problems = append(problems, fmt.Errorf("state %q desconhecido", effect.State))
	}
	if err := errors.Join(problems...); err != nil {
		return core.Effect{}, fmt.Errorf("efeito %s: %w", effectKey, err)
	}
	return effect, nil
}

func stringAttr(item map[string]types.AttributeValue, name string) string {
	value, _ := item[name].(*types.AttributeValueMemberS)
	if value == nil {
		return ""
	}
	return value.Value
}

func timeAttr(item map[string]types.AttributeValue, name string, problems []error) (time.Time, []error) {
	raw := stringAttr(item, name)
	if raw == "" {
		return time.Time{}, problems
	}
	parsed, err := time.Parse(time.RFC3339Nano, raw)
	if err != nil {
		return time.Time{}, append(problems, fmt.Errorf("%s: %w", name, err))
	}
	return parsed, problems
}
