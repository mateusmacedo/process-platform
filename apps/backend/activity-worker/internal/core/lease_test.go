package core

import (
	"context"
	"errors"
	"reflect"
	"testing"
	"testing/synctest"
	"time"
)

func TestRunnerRunRenovaAVagaEAvisaOHeartbeatDuranteAChamada(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		f := newFixture()
		f.clock = systemClock{}
		f.handler.execute = func(context.Context, Request) (Result, error) {
			time.Sleep(12 * time.Second)
			return okResult(), nil
		}
		start := time.Now()

		_, err := f.run(context.Background(), validRequest())

		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		want := []time.Time{start.Add(5*time.Second + 20*time.Second), start.Add(10*time.Second + 20*time.Second)}
		if !reflect.DeepEqual(f.slots.renewals, want) {
			t.Fatalf("renovações %v, esperava %v", f.slots.renewals, want)
		}
		if f.monitor.heartbeatCount() != 2 {
			t.Fatalf("heartbeats %d, esperava 2", f.monitor.heartbeatCount())
		}
	})
}

func TestRunnerRunSegueAChamadaQuandoARenovacaoFalha(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		f := newFixture()
		f.clock = systemClock{}
		f.slots.renewErr = errors.New("vaga tomada")
		f.handler.execute = func(context.Context, Request) (Result, error) {
			time.Sleep(6 * time.Second)
			return okResult(), nil
		}

		_, err := f.run(context.Background(), validRequest())

		if err != nil {
			t.Fatalf("Run: %v", err)
		}
		if steps := f.monitor.failedSteps(); !reflect.DeepEqual(steps, []Step{StepRenewLease}) {
			t.Fatalf("passos avisados %v", steps)
		}
	})
}

func TestRunnerRunCortaAChamadaNoPrazo(t *testing.T) {
	cases := []struct {
		name        string
		ctxTimeout  time.Duration
		wantElapsed time.Duration
	}{
		{name: "timeout da atividade sem prazo no ctx", wantElapsed: 30 * time.Second},
		{name: "prazo do ctx menos a margem de encerramento", ctxTimeout: 20 * time.Second, wantElapsed: 17 * time.Second},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			synctest.Test(t, func(t *testing.T) {
				f := newFixture()
				f.clock = systemClock{}
				f.handler.execute = func(ctx context.Context, _ Request) (Result, error) {
					<-ctx.Done()
					return Result{}, ctx.Err()
				}
				ctx := context.Background()
				if tc.ctxTimeout > 0 {
					var cancel context.CancelFunc
					ctx, cancel = context.WithTimeout(ctx, tc.ctxTimeout)
					defer cancel()
				}
				start := time.Now()

				_, err := f.run(ctx, validRequest())

				requireActivityError(t, err, KindUncertain, CodeCallUnanswered)
				if elapsed := time.Since(start); elapsed != tc.wantElapsed {
					t.Fatalf("chamada cortada em %v, esperava %v", elapsed, tc.wantElapsed)
				}
				if f.monitor.heartbeatCount() == 0 || f.slots.renewalCount() == 0 {
					t.Fatal("sem heartbeat nem renovação durante a chamada")
				}
			})
		})
	}
}

func TestRenewIntervalRespeitaOMinimo(t *testing.T) {
	cases := map[time.Duration]time.Duration{
		10 * time.Second:       5 * time.Second,
		time.Second:            time.Second,
		500 * time.Millisecond: time.Second,
	}
	for heartbeat, want := range cases {
		if got := renewInterval(heartbeat); got != want {
			t.Errorf("renewInterval(%v) = %v, esperava %v", heartbeat, got, want)
		}
	}
}

func TestCallBudgetUsaOMenorPrazo(t *testing.T) {
	far, cancelFar := context.WithDeadline(context.Background(), testNow.Add(time.Minute))
	defer cancelFar()
	near, cancelNear := context.WithDeadline(context.Background(), testNow.Add(10*time.Second))
	defer cancelNear()

	cases := []struct {
		name string
		ctx  context.Context
		want time.Duration
	}{
		{name: "sem prazo no ctx", ctx: context.Background(), want: 30 * time.Second},
		{name: "prazo do ctx depois do timeout", ctx: far, want: 30 * time.Second},
		{name: "prazo do ctx antes do timeout", ctx: near, want: 7 * time.Second},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := callBudget(tc.ctx, testNow, 30*time.Second); got != tc.want {
				t.Fatalf("callBudget = %v, esperava %v", got, tc.want)
			}
		})
	}
}
