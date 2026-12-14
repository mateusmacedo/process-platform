package dynamo

import (
	"context"
	"sync"

	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"
)

// fakeClient registra cada chamada e responde com os erros e itens dados.
type fakeClient struct {
	mu              sync.Mutex
	item            map[string]types.AttributeValue
	getErr          error
	putErrs         []error
	updateErr       error
	deleteErr       error
	gets            []*dynamodb.GetItemInput
	puts            []*dynamodb.PutItemInput
	updates         []*dynamodb.UpdateItemInput
	deletes         []*dynamodb.DeleteItemInput
	callsWithoutTTL int
}

func (f *fakeClient) observe(ctx context.Context) {
	if _, hasDeadline := ctx.Deadline(); !hasDeadline {
		f.callsWithoutTTL++
	}
}

func (f *fakeClient) GetItem(ctx context.Context, input *dynamodb.GetItemInput, _ ...func(*dynamodb.Options)) (*dynamodb.GetItemOutput, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.observe(ctx)
	f.gets = append(f.gets, input)
	if f.getErr != nil {
		return nil, f.getErr
	}
	return &dynamodb.GetItemOutput{Item: f.item}, nil
}

func (f *fakeClient) PutItem(ctx context.Context, input *dynamodb.PutItemInput, _ ...func(*dynamodb.Options)) (*dynamodb.PutItemOutput, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.observe(ctx)
	f.puts = append(f.puts, input)
	if len(f.putErrs) > 0 {
		err := f.putErrs[0]
		f.putErrs = f.putErrs[1:]
		return nil, err
	}
	return &dynamodb.PutItemOutput{}, nil
}

func (f *fakeClient) UpdateItem(ctx context.Context, input *dynamodb.UpdateItemInput, _ ...func(*dynamodb.Options)) (*dynamodb.UpdateItemOutput, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.observe(ctx)
	f.updates = append(f.updates, input)
	return &dynamodb.UpdateItemOutput{}, f.updateErr
}

func (f *fakeClient) DeleteItem(ctx context.Context, input *dynamodb.DeleteItemInput, _ ...func(*dynamodb.Options)) (*dynamodb.DeleteItemOutput, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.observe(ctx)
	f.deletes = append(f.deletes, input)
	return &dynamodb.DeleteItemOutput{}, f.deleteErr
}

func conditionalFailure() error {
	message := "The conditional request failed"
	return &types.ConditionalCheckFailedException{Message: &message}
}

func numberOf(item map[string]types.AttributeValue, name string) string {
	value, _ := item[name].(*types.AttributeValueMemberN)
	if value == nil {
		return ""
	}
	return value.Value
}
