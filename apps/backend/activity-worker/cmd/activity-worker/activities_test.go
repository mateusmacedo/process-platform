package main

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"log/slog"
	"strings"
	"sync"
	"testing"
	"time"

	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"

	"apps/backend/activity-worker/internal/core"
)

type fakeRunner struct {
	mu    sync.Mutex
	calls int
	run   func(ctx context.Context, request core.Request) (core.Result, error)
}

func (f *fakeRunner) Run(ctx context.Context, request core.Request) (core.Result, error) {
	f.mu.Lock()
	f.calls++
	f.mu.Unlock()
	return f.run(ctx, request)
}

func (f *fakeRunner) callCount() int {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.calls
}

func activityRequest(ref core.ActivityRef) core.Request {
	return core.Request{
		WorkspaceID:  "ws",
		RunID:        "run",
		ActivationID: "act",
		EffectKey:    "ws/run/act/1",
		Activity:     ref,
		Connection:   core.Connection{ID: "c1", Type: core.ConnectionHTTP, Destination: "https://api.exemplo.com", Capacity: 2},
		Input:        map[string]any{"method": "GET", "path": "/pedidos"},
	}
}

func newActivityEnv(runner activityRunner, logger *slog.Logger) *testsuite.TestActivityEnvironment {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestActivityEnvironment()
	registered := &activities{runner: runner, refs: []core.ActivityRef{httpRequestV1, emailSendV1}, logger: logger}
	registered.register(env)
	return env
}

func requireApplicationError(t *testing.T, err error, errorType string) *temporal.ApplicationError {
	t.Helper()
	var appErr *temporal.ApplicationError
	if !errors.As(err, &appErr) {
		t.Fatalf("erro %v não é ApplicationError", err)
	}
	if appErr.Type() != errorType {
		t.Fatalf("tipo %q, esperava %q", appErr.Type(), errorType)
	}
	return appErr
}

func detailOf(t *testing.T, appErr *temporal.ApplicationError) failureDetail {
	t.Helper()
	var detail failureDetail
	if err := appErr.Details(&detail); err != nil {
		t.Fatalf("detalhe: %v", err)
	}
	return detail
}

func TestActivitiesExecutaAVersaoRegistradaPeloNome(t *testing.T) {
	var out bytes.Buffer
	runner := &fakeRunner{run: func(context.Context, core.Request) (core.Result, error) {
		return core.Result{Output: map[string]any{"status": 201}, Effect: core.EffectSummary{Summary: "HTTP 201"}}, nil
	}}
	env := newActivityEnv(runner, newLogger(&out, slog.LevelInfo))

	value, err := env.ExecuteActivity(httpRequestV1.TaskName(), activityRequest(httpRequestV1))

	if err != nil {
		t.Fatalf("ExecuteActivity: %v", err)
	}
	var result core.Result
	if err := value.Get(&result); err != nil {
		t.Fatalf("resultado: %v", err)
	}
	if result.Output["status"] != float64(201) || result.Effect.Summary != "HTTP 201" {
		t.Fatalf("resultado %+v", result)
	}
	for _, snippet := range []string{`"activity_completed"`, `"activity":"http.request.v1"`, `"effectKey":"ws/run/act/1"`, `"attempt":`} {
		if !strings.Contains(out.String(), snippet) {
			t.Errorf("log sem %s: %s", snippet, out.String())
		}
	}
}

func TestActivitiesTraduzAFalhaDoNucleoParaOTemporal(t *testing.T) {
	cause := errors.New("detalhe interno do SDK")
	cases := []struct {
		name         string
		err          error
		wantType     string
		nonRetryable bool
		wantDetail   failureDetail
	}{
		{
			name:         "permanente não repete e leva code e message",
			err:          &core.ActivityError{Kind: core.KindFailed, Code: "http_client_error", Message: "O destino recusou a chamada com HTTP 404.", Cause: cause},
			wantType:     errorTypeFailed,
			nonRetryable: true,
			wantDetail:   failureDetail{Code: "http_client_error", Message: "O destino recusou a chamada com HTTP 404."},
		},
		{
			name:         "incerta não repete e leva só message",
			err:          &core.ActivityError{Kind: core.KindUncertain, Code: "no_response", Message: "A chamada saiu e o destino não respondeu.", Cause: cause},
			wantType:     errorTypeUncertain,
			nonRetryable: true,
			wantDetail:   failureDetail{Message: "A chamada saiu e o destino não respondeu."},
		},
		{
			name:       "transitória repete",
			err:        &core.ActivityError{Kind: core.KindTransient, Code: core.CodeNoSlot, Message: "A conexão está no limite de chamadas simultâneas.", Cause: cause},
			wantType:   errorTypeTransient,
			wantDetail: failureDetail{Code: core.CodeNoSlot, Message: "A conexão está no limite de chamadas simultâneas."},
		},
		{
			name:       "erro sem classificação vira transitório interno",
			err:        cause,
			wantType:   errorTypeTransient,
			wantDetail: failureDetail{Code: codeInternal, Message: messageInternal},
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			var out bytes.Buffer
			runner := &fakeRunner{run: func(context.Context, core.Request) (core.Result, error) { return core.Result{}, tc.err }}
			env := newActivityEnv(runner, newLogger(&out, slog.LevelInfo))

			_, err := env.ExecuteActivity(httpRequestV1.TaskName(), activityRequest(httpRequestV1))

			appErr := requireApplicationError(t, err, tc.wantType)
			if appErr.NonRetryable() != tc.nonRetryable {
				t.Fatalf("NonRetryable = %v", appErr.NonRetryable())
			}
			if detail := detailOf(t, appErr); detail != tc.wantDetail {
				t.Fatalf("detalhe %+v, esperava %+v", detail, tc.wantDetail)
			}
			if strings.Contains(appErr.Error(), cause.Error()) {
				t.Fatalf("a causa foi para o Temporal: %v", appErr)
			}
			if !strings.Contains(out.String(), `"activity_failed"`) || !strings.Contains(out.String(), cause.Error()) {
				t.Fatalf("log sem a falha e a causa: %s", out.String())
			}
		})
	}
}

func TestApplicationErrorLevaOAtrasoDaTransitoriaAoTemporal(t *testing.T) {
	cases := []struct {
		name       string
		retryAfter time.Duration
	}{
		{name: "janela cheia repete no minuto seguinte", retryAfter: 19 * time.Second},
		{name: "sem atraso segue a política", retryAfter: 0},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			err := applicationError(&core.ActivityError{Kind: core.KindTransient, Code: core.CodeRateLimited, Message: "A conexão chegou ao limite de chamadas por minuto.", RetryAfter: tc.retryAfter})

			appErr := requireApplicationError(t, err, errorTypeTransient)
			if appErr.NonRetryable() || appErr.NextRetryDelay() != tc.retryAfter {
				t.Fatalf("NonRetryable %v, NextRetryDelay %v, esperava %v", appErr.NonRetryable(), appErr.NextRetryDelay(), tc.retryAfter)
			}
			want := failureDetail{Code: core.CodeRateLimited, Message: "A conexão chegou ao limite de chamadas por minuto."}
			if detail := detailOf(t, appErr); detail != want {
				t.Fatalf("detalhe %+v, esperava %+v", detail, want)
			}
		})
	}
}

func TestActivitiesRecusaPedidoDeOutraAtividade(t *testing.T) {
	runner := &fakeRunner{run: func(context.Context, core.Request) (core.Result, error) { return core.Result{}, nil }}
	env := newActivityEnv(runner, discardLogger())

	_, err := env.ExecuteActivity(httpRequestV1.TaskName(), activityRequest(emailSendV1))

	appErr := requireApplicationError(t, err, errorTypeFailed)
	if !appErr.NonRetryable() || detailOf(t, appErr).Code != core.CodeInvalidRequest || runner.callCount() != 0 {
		t.Fatalf("erro %v, chamadas %d", appErr, runner.callCount())
	}
}

func TestEngineMonitorLigaOHeartbeatAoTemporalEOAvisoAoLogDaTentativa(t *testing.T) {
	var out bytes.Buffer
	logger := newLogger(&out, slog.LevelInfo)
	monitor := engineMonitor{logger: logger}
	runner := &fakeRunner{run: func(ctx context.Context, _ core.Request) (core.Result, error) {
		monitor.Heartbeat(ctx)
		monitor.StepFailed(ctx, core.StepRenewLease, errors.New("vaga tomada"))
		return core.Result{}, nil
	}}
	env := newActivityEnv(runner, logger)
	var mu sync.Mutex
	heartbeats := 0
	env.SetOnActivityHeartbeatListener(func(*activity.Info, converter.EncodedValues) {
		mu.Lock()
		defer mu.Unlock()
		heartbeats++
	})

	_, err := env.ExecuteActivity(httpRequestV1.TaskName(), activityRequest(httpRequestV1))

	if err != nil {
		t.Fatalf("ExecuteActivity: %v", err)
	}
	mu.Lock()
	defer mu.Unlock()
	if heartbeats != 1 {
		t.Fatalf("heartbeats %d, esperava 1", heartbeats)
	}
	for _, snippet := range []string{`"activity_step_failed"`, `"step":"renew_lease"`, `"effectKey":"ws/run/act/1"`} {
		if !strings.Contains(out.String(), snippet) {
			t.Errorf("log sem %s: %s", snippet, out.String())
		}
	}
}

func TestActivitiesLevamACorrelacaoEmTodaLinhaDaTentativa(t *testing.T) {
	var out bytes.Buffer
	logger := newLogger(&out, slog.LevelInfo)
	monitor := engineMonitor{logger: logger}
	runner := &fakeRunner{run: func(ctx context.Context, _ core.Request) (core.Result, error) {
		monitor.StepFailed(ctx, core.StepReleaseSlot, errors.New("vaga já liberada"))
		return core.Result{}, &core.ActivityError{Kind: core.KindFailed, Code: "http_client_error", Message: "O destino recusou a chamada com HTTP 404."}
	}}
	env := newActivityEnv(runner, logger)

	_, _ = env.ExecuteActivity(httpRequestV1.TaskName(), activityRequest(httpRequestV1))

	lines := attemptLines(t, &out)
	if len(lines) != 2 || lines[0]["message"] != "activity_step_failed" || lines[1]["message"] != "activity_failed" {
		t.Fatalf("esperava o aviso do monitor e a linha da tentativa: %v", lines)
	}
	want := map[string]string{"workspaceId": "ws", "runId": "run", "activationId": "act", "effectKey": "ws/run/act/1"}
	for _, line := range lines {
		for key, value := range want {
			if line[key] != value {
				t.Errorf("a linha %q deveria levar %s=%q: %v", line["message"], key, value, line)
			}
		}
	}
}

func attemptLines(t *testing.T, out *bytes.Buffer) []map[string]any {
	t.Helper()
	var lines []map[string]any
	for _, raw := range strings.Split(strings.TrimSpace(out.String()), "\n") {
		var line map[string]any
		if err := json.Unmarshal([]byte(raw), &line); err != nil {
			t.Fatalf("linha de log não é JSON: %q", raw)
		}
		if _, fromAttempt := line["activity"]; fromAttempt {
			lines = append(lines, line)
		}
	}
	return lines
}

func TestLoggerFromUsaOReservaForaDaTentativa(t *testing.T) {
	fallback := discardLogger()

	if loggerFrom(context.Background(), fallback) != fallback {
		t.Fatal("não usou o logger reserva")
	}
}
