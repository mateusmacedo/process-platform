package dynamo

import (
	"context"
	"errors"
	"fmt"
	"hash/fnv"
	"strconv"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"

	"apps/backend/activity-worker/internal/core"
)

const (
	connectionPrefix = "CONN#"
	slotPrefix       = "SLOT#"
	attrHolder       = "holder"
	attrLeaseUntil   = "leaseUntil"
)

const (
	holderName   = "#holder"
	holderValue  = ":holder"
	heldByHolder = holderName + " = " + holderValue
)

// WHY: a vaga de uma conexão apagada some sozinha um dia depois do último
// prazo, pelo TTL.
const slotRetention = 24 * time.Hour

// ErrLeaseLost é a vaga que venceu e foi tomada por outro dono antes da
// renovação ou da liberação.
var ErrLeaseLost = errors.New("lease_lost")

// Slots implementa core.SlotPool: PK CONN#<workspaceId>#<connectionId>, SK
// SLOT#<n>, com n de 0 a capacidade - 1.
type Slots struct {
	client Client
	table  string
}

func NewSlots(client Client, table string) *Slots {
	return &Slots{client: client, table: table}
}

func slotItemKey(slotKey core.SlotKey, index int) map[string]types.AttributeValue {
	return key(connectionPrefix+slotKey.WorkspaceID+"#"+slotKey.ConnectionID, slotPrefix+strconv.Itoa(index))
}

// Acquire tenta as vagas uma a uma, a partir de uma posição tirada do dono,
// e para na primeira livre ou vencida.
//
// WHY: começar sempre pela vaga 0 faria todos os workers disputarem a mesma
// linha; a posição pelo dono espalha as tentativas.
func (s *Slots) Acquire(ctx context.Context, claim core.SlotClaim) (core.Lease, bool, error) {
	start := firstSlot(claim.Holder, claim.Capacity)
	for offset := range claim.Capacity {
		index := (start + offset) % claim.Capacity
		taken, err := s.take(ctx, claim, index)
		if err != nil {
			return core.Lease{}, false, err
		}
		if taken {
			return core.Lease{Key: claim.Key, Index: index, Holder: claim.Holder}, true, nil
		}
	}
	return core.Lease{}, false, nil
}

// WHY: o Write de um hash.Hash nunca devolve erro, por contrato da interface.
func firstSlot(holder string, capacity int) int {
	hash := fnv.New32a()
	_, _ = hash.Write([]byte(holder))
	return int(hash.Sum32() % uint32(capacity))
}

func (s *Slots) take(ctx context.Context, claim core.SlotClaim, index int) (bool, error) {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	item := slotItemKey(claim.Key, index)
	item[attrHolder] = stringValue(claim.Holder)
	item[attrLeaseUntil] = epochValue(claim.Until)
	item[attrExpiresAt] = epochValue(claim.Until.Add(slotRetention))
	_, err := s.client.PutItem(ctx, &dynamodb.PutItemInput{
		TableName:                aws.String(s.table),
		Item:                     item,
		ConditionExpression:      aws.String("attribute_not_exists(" + attrPK + ") OR #leaseUntil < :now OR " + heldByHolder),
		ExpressionAttributeNames: map[string]string{"#leaseUntil": attrLeaseUntil, holderName: attrHolder},
		ExpressionAttributeValues: map[string]types.AttributeValue{
			":now":      epochValue(claim.Now),
			holderValue: stringValue(claim.Holder),
		},
	})
	if conditionFailed(err) {
		return false, nil
	}
	if err != nil {
		return false, fmt.Errorf("ocupar a vaga %d: %w", index, err)
	}
	return true, nil
}

func (s *Slots) Renew(ctx context.Context, lease core.Lease, until time.Time) error {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	_, err := s.client.UpdateItem(ctx, &dynamodb.UpdateItemInput{
		TableName:                aws.String(s.table),
		Key:                      slotItemKey(lease.Key, lease.Index),
		UpdateExpression:         aws.String("SET #leaseUntil = :until, #expiresAt = :expiresAt"),
		ConditionExpression:      aws.String(heldByHolder),
		ExpressionAttributeNames: map[string]string{"#leaseUntil": attrLeaseUntil, "#expiresAt": attrExpiresAt, holderName: attrHolder},
		ExpressionAttributeValues: map[string]types.AttributeValue{
			":until":     epochValue(until),
			":expiresAt": epochValue(until.Add(slotRetention)),
			holderValue:  stringValue(lease.Holder),
		},
	})
	return leaseResult("renovar", lease, err)
}

func (s *Slots) Release(ctx context.Context, lease core.Lease) error {
	ctx, cancel := withTimeout(ctx)
	defer cancel()
	_, err := s.client.DeleteItem(ctx, &dynamodb.DeleteItemInput{
		TableName:                 aws.String(s.table),
		Key:                       slotItemKey(lease.Key, lease.Index),
		ConditionExpression:       aws.String(heldByHolder),
		ExpressionAttributeNames:  map[string]string{holderName: attrHolder},
		ExpressionAttributeValues: map[string]types.AttributeValue{holderValue: stringValue(lease.Holder)},
	})
	return leaseResult("liberar", lease, err)
}

func leaseResult(action string, lease core.Lease, err error) error {
	if conditionFailed(err) {
		return fmt.Errorf("%s a vaga %d: %w", action, lease.Index, ErrLeaseLost)
	}
	if err != nil {
		return fmt.Errorf("%s a vaga %d: %w", action, lease.Index, err)
	}
	return nil
}
