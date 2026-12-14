//go:build integration

package dynamo

import (
	"context"
	"crypto/rand"
	"errors"
	"fmt"
	"strconv"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"

	"apps/backend/activity-worker/internal/core"
)

var rateWindowStart = time.Date(2026, 12, 13, 12, 0, 0, 0, time.UTC)

func TestRatesLimitamAJanelaEntreTresReplicas(t *testing.T) {
	table := createTable(t, flociClient(t))
	replicas := []*Rates{NewRates(flociClient(t), table), NewRates(flociClient(t), table), NewRates(flociClient(t), table)}
	claim := core.RateClaim{WorkspaceID: "ws", ConnectionID: "c1", Window: rateWindowStart, Limit: 7}

	const attempts = 30
	var taken atomic.Int32
	var wg sync.WaitGroup
	failures := make(chan error, attempts)
	for i := range attempts {
		wg.Go(func() {
			ok, err := replicas[i%len(replicas)].Take(context.Background(), claim)
			if err != nil {
				failures <- err
				return
			}
			if ok {
				taken.Add(1)
			}
		})
	}
	wg.Wait()
	close(failures)

	for err := range failures {
		t.Error(err)
	}
	if got := taken.Load(); got != 7 {
		t.Fatalf("%d chamadas passaram na janela, esperava exatamente 7 (limite)", got)
	}
	requireWindowItem(t, table, claim, "7")
	next := claim
	next.Window = claim.Window.Add(time.Minute)
	if ok, err := replicas[0].Take(context.Background(), next); err != nil || !ok {
		t.Fatalf("janela do minuto seguinte = %v, %v", ok, err)
	}
}

func requireWindowItem(t *testing.T, table string, claim core.RateClaim, wantCount string) {
	t.Helper()
	output, err := flociClient(t).GetItem(context.Background(), &dynamodb.GetItemInput{
		TableName:      aws.String(table),
		Key:            key(ratePrefix+claim.WorkspaceID+"#"+claim.ConnectionID, strconv.FormatInt(claim.Window.Unix(), 10)),
		ConsistentRead: aws.Bool(true),
	})
	if err != nil {
		t.Fatalf("ler a janela: %v", err)
	}
	wantExpiresAt := strconv.FormatInt(claim.Window.Add(rateRetention).Unix(), 10)
	if numberOf(output.Item, attrCount) != wantCount || numberOf(output.Item, attrExpiresAt) != wantExpiresAt {
		t.Fatalf("janela gravada %+v", output.Item)
	}
}

type instantCall struct{}

func (instantCall) Execute(context.Context, core.Request) (core.Result, error) {
	return core.Result{Output: map[string]any{}, Effect: core.EffectSummary{Summary: "ok"}}, nil
}

type fixedClock struct {
	now time.Time
}

func (c fixedClock) Now() time.Time { return c.now }

func TestRunnerRecusaAChamadaAcimaDaTaxaDaConexao(t *testing.T) {
	client := flociClient(t)
	table := createTable(t, client)
	activity := core.ActivityType{
		Ref:            core.ActivityRef{Name: "instant.call", Version: 1},
		Title:          "Chamada instantânea",
		Category:       core.CategoryRequest,
		ConnectionType: core.ConnectionHTTP,
		Profile:        "standard",
		Timeout:        30 * time.Second,
		Heartbeat:      10 * time.Second,
		Input:          acceptAll{},
	}
	runner, err := core.NewRunner(core.RunnerDeps{
		Catalog:     oneActivity{activity: activity},
		Handlers:    map[core.ActivityRef]core.ActivityHandler{activity.Ref: instantCall{}},
		Effects:     NewEffects(client, table),
		Slots:       NewSlots(client, table),
		Rates:       NewRates(client, table),
		Monitor:     quietMonitor{},
		Clock:       fixedClock{now: rateWindowStart.Add(30 * time.Second)},
		NewHolderID: rand.Text,
	})
	if err != nil {
		t.Fatalf("NewRunner: %v", err)
	}

	var codes []string
	for i := range 5 {
		activation := fmt.Sprintf("act-%d", i)
		_, err := runner.Run(context.Background(), core.Request{
			WorkspaceID:  "ws",
			RunID:        "run",
			ActivationID: activation,
			EffectKey:    "ws/run/" + activation + "/1",
			Activity:     activity.Ref,
			Connection:   core.Connection{ID: "c1", Type: core.ConnectionHTTP, Destination: "https://api.exemplo.com", Capacity: 2, RatePerMinute: 3},
		})
		codes = append(codes, outcomeCode(err))
	}

	want := []string{"ok", "ok", "ok", core.CodeRateLimited, core.CodeRateLimited}
	if fmt.Sprint(codes) != fmt.Sprint(want) {
		t.Fatalf("resultados %v, esperava %v", codes, want)
	}
}

func outcomeCode(err error) string {
	if err == nil {
		return "ok"
	}
	var activityErr *core.ActivityError
	if errors.As(err, &activityErr) {
		return activityErr.Code
	}
	return err.Error()
}
