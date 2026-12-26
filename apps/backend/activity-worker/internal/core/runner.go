package core

import (
	"context"
	"errors"
	"fmt"
	"time"
)

// RunnerDeps são as portas do caso de uso; NewHolderID dá um id novo por
// tentativa, para a vaga só ser renovada e liberada por quem a ocupou.
type RunnerDeps struct {
	Catalog     Catalog
	Handlers    map[ActivityRef]ActivityHandler
	Effects     EffectStore
	Slots       SlotPool
	Rates       RateWindow
	Monitor     Monitor
	Clock       Clock
	NewHolderID func() string
}

// Runner executa uma atividade do catálogo: valida a entrada, consulta o
// efeito, ocupa uma vaga da conexão, conta a chamada na janela por minuto,
// grava o enviado, chama o conector, grava o concluído e libera a vaga.
type Runner struct {
	deps RunnerDeps
}

// NewRunner confere as portas e exige um conector para cada atividade do
// catálogo, para a falta aparecer na partida e não na primeira execução.
func NewRunner(deps RunnerDeps) (*Runner, error) {
	if err := checkDeps(deps); err != nil {
		return nil, err
	}
	var missing []error
	for _, ref := range deps.Catalog.Refs() {
		if deps.Handlers[ref] == nil {
			missing = append(missing, fmt.Errorf("atividade %s sem conector", ref.TaskName()))
		}
	}
	if err := errors.Join(missing...); err != nil {
		return nil, err
	}
	return &Runner{deps: deps}, nil
}

func checkDeps(deps RunnerDeps) error {
	var missing []error
	if deps.Catalog == nil {
		missing = append(missing, errors.New("catálogo ausente"))
	}
	if deps.Effects == nil {
		missing = append(missing, errors.New("registro de efeitos ausente"))
	}
	if deps.Slots == nil {
		missing = append(missing, errors.New("vagas ausentes"))
	}
	if deps.Rates == nil {
		missing = append(missing, errors.New("janela por minuto ausente"))
	}
	if deps.Monitor == nil {
		missing = append(missing, errors.New("monitor ausente"))
	}
	if deps.Clock == nil {
		missing = append(missing, errors.New("relógio ausente"))
	}
	if deps.NewHolderID == nil {
		missing = append(missing, errors.New("gerador de dono da vaga ausente"))
	}
	return errors.Join(missing...)
}

// execution é uma execução já resolvida: a atividade, o conector e se repetir
// depois de a chamada sair é seguro.
type execution struct {
	request    Request
	activity   ActivityType
	handler    ActivityHandler
	repeatable bool
}

// Run executa o pedido e devolve a saída ou um *ActivityError. Um efeito já
// concluído devolve a saída gravada, sem chamar o destino de novo.
func (r *Runner) Run(ctx context.Context, request Request) (Result, error) {
	exec, err := r.resolve(request)
	if err != nil {
		return Result{}, err
	}

	effect, err := r.deps.Effects.Read(ctx, request.EffectKey)
	if err != nil {
		return Result{}, transient(CodeStoreUnavailable, messageStoreUnavailable, err)
	}
	if effect.State == EffectDone {
		return effect.Result, nil
	}
	if effect.State == EffectSent && !exec.repeatable {
		return Result{}, uncertain(CodeEffectUncertain, messageSentBefore, nil)
	}

	lease, err := r.acquire(ctx, exec)
	if err != nil {
		return Result{}, err
	}
	defer r.release(ctx, lease)

	return r.send(ctx, exec, lease)
}

func (r *Runner) resolve(request Request) (execution, error) {
	if err := checkRequest(request); err != nil {
		return execution{}, failed(CodeInvalidRequest, messageInvalidRequest, err)
	}
	taskName := request.Activity.TaskName()
	activity, found := r.deps.Catalog.Find(request.Activity)
	if !found {
		return execution{}, failed(CodeUnknownActivity, fmt.Sprintf("A atividade %s não está no catálogo do worker.", taskName), nil)
	}
	handler := r.deps.Handlers[request.Activity]
	if handler == nil {
		return execution{}, failed(CodeUnsupportedActivity, fmt.Sprintf("A atividade %s não tem conector no worker.", taskName), nil)
	}
	if request.Connection.Type != activity.ConnectionType {
		message := fmt.Sprintf("A atividade %s pede uma conexão %s, e a conexão é %s.", taskName, activity.ConnectionType, request.Connection.Type)
		return execution{}, failed(CodeConnectionMismatch, message, nil)
	}
	input, err := inputRules(activity, request)
	if err != nil {
		return execution{}, failed(CodeInvalidOperation, messageInvalidOperation, err)
	}
	if fields := input.Validate(request.Input); len(fields) > 0 {
		invalid := failed(CodeInvalidInput, messageInvalidInput, nil)
		invalid.Fields = fields
		return execution{}, invalid
	}
	return execution{
		request:    request,
		activity:   activity,
		handler:    handler,
		repeatable: safeToRepeat(activity, request),
	}, nil
}

// inputRules diz quem confere a entrada: o esquema do catálogo ou, na
// atividade guiada por operação, os campos da operação do pedido.
func inputRules(activity ActivityType, request Request) (InputValidator, error) {
	if !activity.ByOperation {
		return activity.Input, nil
	}
	if err := request.Operation.check(); err != nil {
		return nil, err
	}
	return request.Operation, nil
}

// safeToRepeat diz se repetir a chamada depois de ela sair não traz risco: a
// atividade é segura, a conexão identifica a repetição ou a operação só lê.
func safeToRepeat(activity ActivityType, request Request) bool {
	if activity.SafeToRepeat || request.Connection.IdempotencyHeader != "" {
		return true
	}
	return activity.ByOperation && request.Operation.readsOnly()
}

func (r *Runner) acquire(ctx context.Context, exec execution) (Lease, error) {
	request := exec.request
	now := r.deps.Clock.Now()
	claim := SlotClaim{
		Key:      SlotKey{WorkspaceID: request.WorkspaceID, ConnectionID: request.Connection.ID},
		Capacity: request.Connection.Capacity,
		Holder:   request.EffectKey + "#" + r.deps.NewHolderID(),
		Now:      now,
		Until:    now.Add(leaseDuration(exec.activity.Heartbeat)),
	}
	lease, acquired, err := r.deps.Slots.Acquire(ctx, claim)
	if err != nil {
		return Lease{}, transient(CodeStoreUnavailable, messageStoreUnavailable, err)
	}
	if !acquired {
		return Lease{}, transient(CodeNoSlot, messageNoSlot, nil)
	}
	return lease, nil
}

func (r *Runner) release(ctx context.Context, lease Lease) {
	persistCtx, cancel := persistContext(ctx)
	defer cancel()
	if err := r.deps.Slots.Release(persistCtx, lease); err != nil {
		r.deps.Monitor.StepFailed(ctx, StepReleaseSlot, err)
	}
}

func (r *Runner) send(ctx context.Context, exec execution, lease Lease) (Result, error) {
	now := r.deps.Clock.Now()
	budget := callBudget(ctx, now, exec.activity.Timeout)
	if budget <= 0 {
		return Result{}, transient(CodeDeadlineExhausted, messageDeadlineExhausted, nil)
	}
	if err := r.takeRate(ctx, exec.request, now); err != nil {
		return Result{}, err
	}
	mark := SentMark{Key: exec.request.EffectKey, Attempt: lease.Holder, At: now, AllowResend: exec.repeatable}
	if err := r.deps.Effects.MarkSent(ctx, mark); err != nil {
		return r.sentMarkLost(ctx, exec.request.EffectKey, err)
	}

	result, err := r.call(ctx, exec, lease, budget)
	if err != nil {
		return Result{}, r.classify(ctx, exec, err)
	}
	r.recordDone(ctx, exec.request.EffectKey, result)
	return result, nil
}

// takeRate conta a chamada na janela de um minuto da conexão.
//
// WHY: a janela conta depois da vaga, para a repetição por falta de vaga não
// gastar a taxa da conexão sem chamar o destino.
func (r *Runner) takeRate(ctx context.Context, request Request, now time.Time) error {
	claim := RateClaim{
		WorkspaceID:  request.WorkspaceID,
		ConnectionID: request.Connection.ID,
		Window:       now.Truncate(rateWindow),
		Limit:        request.Connection.CallsPerMinute(),
	}
	taken, err := r.deps.Rates.Take(ctx, claim)
	if err != nil {
		return transient(CodeStoreUnavailable, messageStoreUnavailable, err)
	}
	if !taken {
		limited := transient(CodeRateLimited, messageRateLimited, nil)
		limited.RetryAfter = claim.Window.Add(rateWindow).Sub(now) + rateRetrySlack
		return limited
	}
	return nil
}

// sentMarkLost trata a gravação do enviado que não passou. No conflito, outra
// tentativa da mesma chave chegou antes: se ela concluiu, a saída gravada
// vale; senão, ela pode estar chamando o destino agora.
func (r *Runner) sentMarkLost(ctx context.Context, key string, err error) (Result, error) {
	if !errors.Is(err, ErrEffectConflict) {
		return Result{}, transient(CodeStoreUnavailable, messageStoreUnavailable, err)
	}
	effect, readErr := r.deps.Effects.Read(ctx, key)
	if readErr != nil {
		return Result{}, transient(CodeStoreUnavailable, messageStoreUnavailable, errors.Join(err, readErr))
	}
	if effect.State == EffectDone {
		return effect.Result, nil
	}
	return Result{}, uncertain(CodeEffectUncertain, messageConcurrentAttempt, err)
}

func (r *Runner) call(ctx context.Context, exec execution, lease Lease, budget time.Duration) (Result, error) {
	callCtx, cancel := context.WithTimeout(ctx, budget)
	defer cancel()
	stop := r.keepAlive(callCtx, lease, exec.activity.Heartbeat)
	defer stop()
	return exec.handler.Execute(callCtx, exec.request)
}

// classify traduz a falha do conector pelo que se sabe do efeito; erro que
// não é *CallError vale como chamada sem resposta, o lado seguro.
func (r *Runner) classify(ctx context.Context, exec execution, err error) error {
	var call *CallError
	if !errors.As(err, &call) {
		call = &CallError{Outcome: CallUnanswered, Code: CodeCallUnanswered, Message: messageUnanswered, Cause: err}
	}
	switch call.Outcome {
	case CallNotSent:
		return r.notSent(ctx, exec.request.EffectKey, call, err)
	case CallRefused:
		refusal := failed(call.Code, call.Message, err)
		refusal.DeclaredCode = call.DeclaredCode
		return refusal
	default:
		return unanswered(exec, call, err)
	}
}

func unanswered(exec execution, call *CallError, err error) error {
	failure := uncertain(call.Code, call.Message, err)
	if exec.repeatable {
		failure = transient(call.Code, call.Message, err)
	}
	failure.Fields = call.Fields
	return failure
}

// notSent desfaz o enviado de uma chamada que não saiu, para a repetição do
// motor não achar o efeito pendente; se o registro falhar, a repetição vira
// incerta, o lado seguro.
func (r *Runner) notSent(ctx context.Context, key string, call *CallError, err error) error {
	persistCtx, cancel := persistContext(ctx)
	defer cancel()
	if clearErr := r.deps.Effects.ClearSent(persistCtx, key); clearErr != nil {
		return transient(call.Code, call.Message, errors.Join(err, clearErr))
	}
	return transient(call.Code, call.Message, err)
}

func (r *Runner) recordDone(ctx context.Context, key string, result Result) {
	persistCtx, cancel := persistContext(ctx)
	defer cancel()
	if err := r.deps.Effects.MarkDone(persistCtx, key, result, r.deps.Clock.Now()); err != nil {
		r.deps.Monitor.StepFailed(ctx, StepRecordDone, err)
	}
}

const (
	messageInvalidRequest    = "O pedido de execução da atividade está incompleto."
	messageInvalidInput      = "A entrada da atividade não segue o esquema dela."
	messageInvalidOperation  = "A operação do contrato está incompleta. Publique o processo de novo."
	messageStoreUnavailable  = "O registro de execuções do worker está indisponível."
	messageNoSlot            = "A conexão está no limite de chamadas simultâneas."
	messageRateLimited       = "A conexão chegou ao limite de chamadas por minuto."
	messageSentBefore        = "Uma tentativa anterior enviou a chamada e não registrou o resultado."
	messageConcurrentAttempt = "Outra tentativa está enviando a mesma chamada."
	messageUnanswered        = "A chamada saiu e não houve resposta."
	messageDeadlineExhausted = "O prazo da atividade acabou antes de a chamada sair."
)
