//go:build integration

package dynamo

import (
	"context"
	"crypto/rand"
	"errors"
	"fmt"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"

	"apps/backend/activity-worker/internal/core"
)

// flociEndpoint é o único ambiente AWS dos testes de integração; as
// credenciais são as fictícias do Floci.
const flociEndpoint = "http://localhost:4566"

func flociClient(t *testing.T) *dynamodb.Client {
	t.Helper()
	awsConfig, err := awsconfig.LoadDefaultConfig(context.Background(),
		awsconfig.WithRegion("us-east-1"),
		awsconfig.WithCredentialsProvider(credentials.NewStaticCredentialsProvider("test", "test", "")),
		awsconfig.WithBaseEndpoint(flociEndpoint),
	)
	if err != nil {
		t.Fatalf("configuração da AWS: %v", err)
	}
	return dynamodb.NewFromConfig(awsConfig)
}

// createTable cria uma tabela de nome único no formato da tabela do worker e
// a apaga no fim do teste.
func createTable(t *testing.T, client *dynamodb.Client) string {
	t.Helper()
	ctx := context.Background()
	name := "activity-worker-it-" + strings.ToLower(rand.Text()[:12])
	_, err := client.CreateTable(ctx, &dynamodb.CreateTableInput{
		TableName:   aws.String(name),
		BillingMode: types.BillingModePayPerRequest,
		AttributeDefinitions: []types.AttributeDefinition{
			{AttributeName: aws.String(attrPK), AttributeType: types.ScalarAttributeTypeS},
			{AttributeName: aws.String(attrSK), AttributeType: types.ScalarAttributeTypeS},
		},
		KeySchema: []types.KeySchemaElement{
			{AttributeName: aws.String(attrPK), KeyType: types.KeyTypeHash},
			{AttributeName: aws.String(attrSK), KeyType: types.KeyTypeRange},
		},
	})
	if err != nil {
		t.Fatalf("criar a tabela %s: %v", name, err)
	}
	t.Cleanup(func() {
		if _, err := client.DeleteTable(context.Background(), &dynamodb.DeleteTableInput{TableName: aws.String(name)}); err != nil {
			t.Errorf("apagar a tabela %s: %v", name, err)
		}
	})
	waiter := dynamodb.NewTableExistsWaiter(client)
	if err := waiter.Wait(ctx, &dynamodb.DescribeTableInput{TableName: aws.String(name)}, 30*time.Second); err != nil {
		t.Fatalf("esperar a tabela %s: %v", name, err)
	}
	return name
}

func TestEffectsNoDynamoDBDoFloci(t *testing.T) {
	client := flociClient(t)
	effects := NewEffects(client, createTable(t, client))
	ctx := context.Background()
	at := time.Now().UTC().Truncate(time.Millisecond)
	first := core.SentMark{Key: "ws/run/act/1", Attempt: "a1", At: at}

	steps := []struct {
		name string
		run  func() error
		want error
	}{
		{name: "grava o primeiro enviado", run: func() error { return effects.MarkSent(ctx, first) }},
		{name: "aceita a repetição da mesma tentativa", run: func() error { return effects.MarkSent(ctx, first) }},
		{name: "recusa outra tentativa", run: func() error {
			return effects.MarkSent(ctx, core.SentMark{Key: first.Key, Attempt: "a2", At: at})
		}, want: core.ErrEffectConflict},
		{name: "aceita outra tentativa com repetição segura", run: func() error {
			return effects.MarkSent(ctx, core.SentMark{Key: first.Key, Attempt: "a2", At: at, AllowResend: true})
		}},
		{name: "desfaz o enviado", run: func() error { return effects.ClearSent(ctx, first.Key) }},
		{name: "grava de novo depois de desfeito", run: func() error { return effects.MarkSent(ctx, first) }},
		{name: "grava o concluído", run: func() error {
			result := core.Result{Output: map[string]any{"status": 201}, Effect: core.EffectSummary{Summary: "HTTP 201"}}
			return effects.MarkDone(ctx, first.Key, result, at.Add(time.Second))
		}},
		{name: "não desfaz o concluído", run: func() error { return effects.ClearSent(ctx, first.Key) }},
		{name: "recusa enviado sobre o concluído", run: func() error {
			return effects.MarkSent(ctx, core.SentMark{Key: first.Key, Attempt: "a3", At: at, AllowResend: true})
		}, want: core.ErrEffectConflict},
	}
	for _, step := range steps {
		if err := step.run(); !errors.Is(err, step.want) {
			t.Fatalf("%s: %v, esperava %v", step.name, err, step.want)
		}
	}

	effect, err := effects.Read(ctx, first.Key)
	if err != nil {
		t.Fatalf("Read: %v", err)
	}
	if effect.State != core.EffectDone || effect.Result.Output["status"] != float64(201) || effect.Result.Effect.Summary != "HTTP 201" || !effect.SentAt.Equal(at) {
		t.Fatalf("efeito %+v", effect)
	}
	absent, err := effects.Read(ctx, "ws/run/act/2")
	if err != nil || absent.State != core.EffectAbsent {
		t.Fatalf("efeito ausente = %+v, %v", absent, err)
	}
}

type slowCall struct {
	active    atomic.Int32
	maxActive atomic.Int32
}

func (s *slowCall) Execute(context.Context, core.Request) (core.Result, error) {
	now := s.active.Add(1)
	for {
		seen := s.maxActive.Load()
		if now <= seen || s.maxActive.CompareAndSwap(seen, now) {
			break
		}
	}
	time.Sleep(400 * time.Millisecond)
	s.active.Add(-1)
	return core.Result{Output: map[string]any{}, Effect: core.EffectSummary{Summary: "ok"}}, nil
}

type acceptAll struct{}

func (acceptAll) Validate(map[string]any) []core.FieldViolation { return nil }

type oneActivity struct {
	activity core.ActivityType
}

func (c oneActivity) Find(ref core.ActivityRef) (core.ActivityType, bool) {
	return c.activity, ref == c.activity.Ref
}

func (c oneActivity) Refs() []core.ActivityRef {
	return []core.ActivityRef{c.activity.Ref}
}

type quietMonitor struct{}

func (quietMonitor) Heartbeat(context.Context) {}

func (quietMonitor) StepFailed(context.Context, core.Step, error) {}

type wallClock struct{}

func (wallClock) Now() time.Time { return time.Now() }

// runUntilSlot repete a execução enquanto a conexão está no limite, como o
// Temporal faria com a falha transitória no_slot.
func runUntilSlot(ctx context.Context, runner *core.Runner, request core.Request) error {
	for {
		_, err := runner.Run(ctx, request)
		var activityErr *core.ActivityError
		if !errors.As(err, &activityErr) || activityErr.Code != core.CodeNoSlot {
			return err
		}
		select {
		case <-ctx.Done():
			return ctx.Err()
		case <-time.After(100 * time.Millisecond):
		}
	}
}

func TestSlotsLimitamAsChamadasSimultaneasEntreTresRunners(t *testing.T) {
	table := createTable(t, flociClient(t))
	activity := core.ActivityType{
		Ref:            core.ActivityRef{Name: "slow.call", Version: 1},
		Title:          "Chamada lenta",
		Category:       core.CategoryRequest,
		ConnectionType: core.ConnectionHTTP,
		Profile:        "standard",
		Timeout:        30 * time.Second,
		Heartbeat:      10 * time.Second,
		Input:          acceptAll{},
	}
	call := &slowCall{}
	runners := make([]*core.Runner, 3)
	for i := range runners {
		client := flociClient(t)
		runner, err := core.NewRunner(core.RunnerDeps{
			Catalog:     oneActivity{activity: activity},
			Handlers:    map[core.ActivityRef]core.ActivityHandler{activity.Ref: call},
			Effects:     NewEffects(client, table),
			Slots:       NewSlots(client, table),
			Rates:       NewRates(client, table),
			Monitor:     quietMonitor{},
			Clock:       wallClock{},
			NewHolderID: rand.Text,
		})
		if err != nil {
			t.Fatalf("NewRunner: %v", err)
		}
		runners[i] = runner
	}

	const executions = 12
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	defer cancel()
	var wg sync.WaitGroup
	failures := make(chan error, executions)
	for i := range executions {
		wg.Go(func() {
			activation := fmt.Sprintf("act-%d", i)
			request := core.Request{
				WorkspaceID:  "ws",
				RunID:        "run",
				ActivationID: activation,
				EffectKey:    "ws/run/" + activation + "/1",
				Activity:     activity.Ref,
				Connection:   core.Connection{ID: "c1", Type: core.ConnectionHTTP, Destination: "https://api.exemplo.com", Capacity: 2},
			}
			if err := runUntilSlot(ctx, runners[i%len(runners)], request); err != nil {
				failures <- fmt.Errorf("%s: %w", activation, err)
			}
		})
	}
	wg.Wait()
	close(failures)

	for err := range failures {
		t.Error(err)
	}
	if peak := call.maxActive.Load(); peak != 2 {
		t.Fatalf("pico de %d chamadas simultâneas, esperava exatamente 2 (capacidade)", peak)
	}
}

func TestSlotsDevolvemAVagaDeUmDonoQueSumiu(t *testing.T) {
	client := flociClient(t)
	slots := NewSlots(client, createTable(t, client))
	ctx := context.Background()
	key := core.SlotKey{WorkspaceID: "ws", ConnectionID: "c1"}
	start := time.Now()
	until := start.Add(2 * time.Second)

	var dead []core.Lease
	for _, holder := range []string{"morto-1", "morto-2"} {
		lease, acquired, err := slots.Acquire(ctx, core.SlotClaim{Key: key, Capacity: 2, Holder: holder, Now: start, Until: until})
		if err != nil || !acquired {
			t.Fatalf("ocupar para %s: %v, %v", holder, acquired, err)
		}
		dead = append(dead, lease)
	}
	_, acquired, err := slots.Acquire(ctx, core.SlotClaim{Key: key, Capacity: 2, Holder: "vivo", Now: time.Now(), Until: time.Now().Add(20 * time.Second)})
	if err != nil || acquired {
		t.Fatalf("ocupou vaga dentro do prazo dos donos: %v, %v", acquired, err)
	}

	time.Sleep(time.Until(until.Truncate(time.Second).Add(1100 * time.Millisecond)))

	now := time.Now()
	lease, acquired, err := slots.Acquire(ctx, core.SlotClaim{Key: key, Capacity: 2, Holder: "vivo", Now: now, Until: now.Add(20 * time.Second)})
	if err != nil || !acquired {
		t.Fatalf("a vaga vencida não voltou: %v, %v", acquired, err)
	}
	for _, old := range dead {
		if old.Index != lease.Index {
			continue
		}
		if err := slots.Renew(ctx, old, now.Add(time.Minute)); !errors.Is(err, ErrLeaseLost) {
			t.Fatalf("o dono antigo renovou a vaga tomada: %v", err)
		}
		if err := slots.Release(ctx, old); !errors.Is(err, ErrLeaseLost) {
			t.Fatalf("o dono antigo liberou a vaga tomada: %v", err)
		}
	}
	if err := slots.Release(ctx, lease); err != nil {
		t.Fatalf("o dono novo não liberou: %v", err)
	}
}
