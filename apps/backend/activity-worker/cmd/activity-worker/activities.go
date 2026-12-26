package main

import (
	"cmp"
	"context"
	"errors"
	"fmt"
	"log/slog"
	"time"

	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/temporal"

	"apps/backend/activity-worker/internal/core"
)

// Tipos do ApplicationError que o interpretador do run-worker lê (desenho da
// entrega 07, seção 4): ActivityTransient repete; ActivityFailed e
// UncertainEffect não repetem e abrem incidente.
const (
	errorTypeTransient = "ActivityTransient"
	errorTypeFailed    = "ActivityFailed"
	errorTypeUncertain = "UncertainEffect"
)

const (
	codeInternal       = "internal"
	messageInternal    = "Erro interno do worker de atividades."
	messageWrongTarget = "O pedido não é da atividade agendada."
)

// failureDetail é o detalhe do ApplicationError: code e message na falha
// permanente e na transitória, só message no efeito incerto.
type failureDetail struct {
	Code    string `json:"code,omitempty"`
	Message string `json:"message"`
}

type activityRunner interface {
	Run(ctx context.Context, request core.Request) (core.Result, error)
}

// activityRegistry é o registro de atividades do worker do Temporal (e do
// ambiente de teste do SDK).
type activityRegistry interface {
	RegisterActivityWithOptions(activityFn any, options activity.RegisterOptions)
}

// activities liga as entradas do catálogo ao caso de uso, uma atividade do
// Temporal por versão, com o nome <name>.v<version>.
type activities struct {
	runner activityRunner
	refs   []core.ActivityRef
	logger *slog.Logger
}

func (a *activities) register(registry activityRegistry) {
	for _, ref := range a.refs {
		registry.RegisterActivityWithOptions(a.handlerFor(ref), activity.RegisterOptions{Name: ref.TaskName()})
	}
}

func (a *activities) handlerFor(ref core.ActivityRef) func(context.Context, core.Request) (core.Result, error) {
	return func(ctx context.Context, request core.Request) (core.Result, error) {
		return a.execute(ctx, ref, request)
	}
}

// execute roda uma tentativa e emite uma linha de log por tentativa, com o
// resultado; o prazo e o cancelamento vêm do ctx da atividade.
func (a *activities) execute(ctx context.Context, ref core.ActivityRef, request core.Request) (core.Result, error) {
	started := time.Now()
	logger := a.logger.With(attemptAttrs(ctx, ref, request)...)
	ctx = withLogger(ctx, logger)

	if request.Activity != ref {
		logger.WarnContext(ctx, "activity_failed", "kind", core.KindFailed, "code", core.CodeInvalidRequest, "error", fmt.Sprintf("pedido de %s", request.Activity.TaskName()))
		return core.Result{}, temporal.NewNonRetryableApplicationError(messageWrongTarget, errorTypeFailed, nil, failureDetail{Code: core.CodeInvalidRequest, Message: messageWrongTarget})
	}

	result, err := a.runner.Run(ctx, request)
	report(ctx, logger, time.Since(started), err)
	if err != nil {
		return core.Result{}, applicationError(err)
	}
	return result, nil
}

// attemptAttrs é o contexto de toda linha da tentativa: a atividade, a chave do
// efeito e o número da tentativa, mais o workspace, a execução e a ativação,
// que ligam a linha aos logs do run e do task, e a operação do contrato, quando
// a etapa chama uma.
func attemptAttrs(ctx context.Context, ref core.ActivityRef, request core.Request) []any {
	attrs := []any{
		"activity", ref.TaskName(),
		"effectKey", request.EffectKey,
		"attempt", activity.GetInfo(ctx).Attempt,
		"workspaceId", request.WorkspaceID,
		"runId", request.RunID,
		"activationId", request.ActivationID,
	}
	if request.Operation != nil {
		attrs = append(attrs, "operationRef", request.Operation.Ref)
	}
	return attrs
}

func report(ctx context.Context, logger *slog.Logger, elapsed time.Duration, err error) {
	durationMs := elapsed.Milliseconds()
	if err == nil {
		logger.InfoContext(ctx, "activity_completed", "durationMs", durationMs)
		return
	}
	var activityErr *core.ActivityError
	if errors.As(err, &activityErr) {
		logger.WarnContext(ctx, "activity_failed", "durationMs", durationMs, "kind", activityErr.Kind, "code", activityErr.Code, "fields", activityErr.Fields, "error", err)
		return
	}
	logger.ErrorContext(ctx, "activity_failed", "durationMs", durationMs, "error", err)
}

// applicationError traduz a falha do núcleo para o ApplicationError do
// Temporal; o RetryAfter da transitória vira o NextRetryDelay.
//
// WHY: só a mensagem segura e o code vão para o histórico do Temporal (e dali
// para a tela do incidente); a causa fica no log desta tentativa. O erro que a
// operação declara leva o código dela, que o processo lança para a borda.
func applicationError(err error) error {
	var activityErr *core.ActivityError
	if !errors.As(err, &activityErr) {
		return temporal.NewApplicationError(messageInternal, errorTypeTransient, failureDetail{Code: codeInternal, Message: messageInternal})
	}
	switch activityErr.Kind {
	case core.KindFailed:
		detail := failureDetail{Code: cmp.Or(activityErr.DeclaredCode, activityErr.Code), Message: activityErr.Message}
		return temporal.NewNonRetryableApplicationError(activityErr.Message, errorTypeFailed, nil, detail)
	case core.KindUncertain:
		return temporal.NewNonRetryableApplicationError(activityErr.Message, errorTypeUncertain, nil, failureDetail{Message: activityErr.Message})
	default:
		detail := failureDetail{Code: activityErr.Code, Message: activityErr.Message}
		return temporal.NewApplicationErrorWithOptions(activityErr.Message, errorTypeTransient, temporal.ApplicationErrorOptions{
			Details:        []any{detail},
			NextRetryDelay: activityErr.RetryAfter,
		})
	}
}

// engineMonitor liga a porta core.Monitor ao heartbeat do Temporal e ao log
// da tentativa.
type engineMonitor struct {
	logger *slog.Logger
}

func (m engineMonitor) Heartbeat(ctx context.Context) {
	activity.RecordHeartbeat(ctx)
}

func (m engineMonitor) StepFailed(ctx context.Context, step core.Step, err error) {
	loggerFrom(ctx, m.logger).WarnContext(ctx, "activity_step_failed", "step", step, "error", err)
}

type loggerKey struct{}

// WHY: o logger da tentativa (com atividade, chave e tentativa) viaja no ctx,
// para o aviso do monitor sair com o mesmo contexto da linha da tentativa.
func withLogger(ctx context.Context, logger *slog.Logger) context.Context {
	return context.WithValue(ctx, loggerKey{}, logger)
}

func loggerFrom(ctx context.Context, fallback *slog.Logger) *slog.Logger {
	if logger, ok := ctx.Value(loggerKey{}).(*slog.Logger); ok {
		return logger
	}
	return fallback
}

type systemClock struct{}

func (systemClock) Now() time.Time {
	return time.Now()
}
