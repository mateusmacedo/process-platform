package core

import (
	"context"
	"errors"
	"reflect"
	"strings"
	"testing"
	"time"
)

var testNow = time.Date(2026, 12, 13, 12, 0, 0, 0, time.UTC)

const testEffectKey = "ws/run/act/1"

func okResult() Result {
	return Result{Output: map[string]any{"status": float64(201)}, Effect: EffectSummary{Summary: "HTTP 201"}}
}

func validRequest() Request {
	return Request{
		WorkspaceID:  "ws",
		RunID:        "run",
		ActivationID: "act",
		EffectKey:    testEffectKey,
		Activity:     httpRequestV1,
		Connection:   Connection{ID: "c1", Type: ConnectionHTTP, Destination: "https://api.exemplo.com", Capacity: 5},
		Input:        map[string]any{"method": "POST", "path": "/pedidos"},
		Origin:       Origin{PersonID: "p1"},
	}
}

type fixture struct {
	activity ActivityType
	handlers map[ActivityRef]ActivityHandler
	handler  *fakeHandler
	effects  *fakeEffects
	slots    *fakeSlots
	rates    *fakeRates
	monitor  *fakeMonitor
	clock    Clock
}

func newFixture() *fixture {
	handler := &fakeHandler{execute: func(context.Context, Request) (Result, error) { return okResult(), nil }}
	return &fixture{
		activity: ActivityType{
			Ref:            httpRequestV1,
			Title:          "Requisição HTTP",
			Category:       CategoryRequest,
			ConnectionType: ConnectionHTTP,
			Profile:        "standard",
			Timeout:        30 * time.Second,
			Heartbeat:      10 * time.Second,
			Input:          validatorFunc(acceptAll),
		},
		handlers: map[ActivityRef]ActivityHandler{httpRequestV1: handler},
		handler:  handler,
		effects:  newFakeEffects(),
		slots:    &fakeSlots{},
		rates:    &fakeRates{},
		monitor:  &fakeMonitor{},
		clock:    fixedClock{now: testNow},
	}
}

func (f *fixture) deps() RunnerDeps {
	return RunnerDeps{
		Catalog:     fakeCatalog{f.activity.Ref: f.activity},
		Handlers:    f.handlers,
		Effects:     f.effects,
		Slots:       f.slots,
		Rates:       f.rates,
		Monitor:     f.monitor,
		Clock:       f.clock,
		NewHolderID: func() string { return "h1" },
	}
}

func (f *fixture) run(ctx context.Context, request Request) (Result, error) {
	runner := &Runner{deps: f.deps()}
	return runner.Run(ctx, request)
}

func requireActivityError(t *testing.T, err error, kind Kind, code string) *ActivityError {
	t.Helper()
	var activityErr *ActivityError
	if !errors.As(err, &activityErr) {
		t.Fatalf("erro %v não é *ActivityError", err)
	}
	if activityErr.Kind != kind || activityErr.Code != code {
		t.Fatalf("erro = %s %s, esperava %s %s (%v)", activityErr.Kind, activityErr.Code, kind, code, err)
	}
	return activityErr
}

func TestRunnerRunConcluiAChamadaEGravaOEfeito(t *testing.T) {
	f := newFixture()

	result, err := f.run(context.Background(), validRequest())

	if err != nil {
		t.Fatalf("Run: %v", err)
	}
	if !reflect.DeepEqual(result, okResult()) {
		t.Fatalf("resultado %+v", result)
	}
	if state := f.effects.stateOf(testEffectKey); state != EffectDone {
		t.Fatalf("efeito %q, esperava done", state)
	}
	if mark := f.effects.marks[0]; mark.AllowResend || !mark.At.Equal(testNow) || mark.Attempt != testEffectKey+"#h1" {
		t.Fatalf("enviado gravado como %+v", mark)
	}
	wantClaim := SlotClaim{
		Key:      SlotKey{WorkspaceID: "ws", ConnectionID: "c1"},
		Capacity: 5,
		Holder:   testEffectKey + "#h1",
		Now:      testNow,
		Until:    testNow.Add(20 * time.Second),
	}
	if !reflect.DeepEqual(f.slots.claims, []SlotClaim{wantClaim}) {
		t.Fatalf("vagas pedidas %+v", f.slots.claims)
	}
	if len(f.slots.released) != 1 || f.slots.released[0].Holder != wantClaim.Holder {
		t.Fatalf("vagas liberadas %+v", f.slots.released)
	}
}

func TestRunnerRunContaAChamadaNaJanelaDoMinutoDaConexao(t *testing.T) {
	cases := []struct {
		name      string
		rate      int
		wantLimit int
	}{
		{name: "sem ratePerMinute vale o padrão", rate: 0, wantLimit: 60},
		{name: "com ratePerMinute da conexão", rate: 5, wantLimit: 5},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			f := newFixture()
			f.clock = fixedClock{now: testNow.Add(42 * time.Second)}
			request := validRequest()
			request.Connection.RatePerMinute = tc.rate

			_, err := f.run(context.Background(), request)

			if err != nil {
				t.Fatalf("Run: %v", err)
			}
			want := []RateClaim{{WorkspaceID: "ws", ConnectionID: "c1", Window: testNow, Limit: tc.wantLimit}}
			if !reflect.DeepEqual(f.rates.claims, want) {
				t.Fatalf("janela pedida %+v, esperava %+v", f.rates.claims, want)
			}
		})
	}
}

func TestRunnerRunJanelaCheiaLiberaAVagaSemGravarOEnviado(t *testing.T) {
	f := newFixture()
	f.rates.full = true
	f.clock = fixedClock{now: testNow.Add(42 * time.Second)}

	_, err := f.run(context.Background(), validRequest())

	limited := requireActivityError(t, err, KindTransient, CodeRateLimited)
	if limited.RetryAfter != 19*time.Second {
		t.Fatalf("RetryAfter %v, esperava 19s (18 s até o minuto seguinte mais 1 s de folga)", limited.RetryAfter)
	}
	if len(f.slots.claims) != 1 || len(f.slots.released) != 1 {
		t.Fatalf("vagas pedidas %d e liberadas %d", len(f.slots.claims), len(f.slots.released))
	}
	if len(f.effects.marks) != 0 || f.handler.callCount() != 0 {
		t.Fatal("gravou o enviado ou chamou o destino com a janela cheia")
	}
}

func TestRunnerRunSemVagaNaoGastaAJanela(t *testing.T) {
	f := newFixture()
	f.slots.full = true

	_, err := f.run(context.Background(), validRequest())

	noSlot := requireActivityError(t, err, KindTransient, CodeNoSlot)
	if noSlot.RetryAfter != 0 {
		t.Fatalf("falta de vaga pediu atraso %v, esperava o intervalo da política", noSlot.RetryAfter)
	}
	if len(f.rates.claims) != 0 {
		t.Fatalf("gastou a janela sem vaga: %+v", f.rates.claims)
	}
}

func TestRunnerRunDevolveASaidaGravadaSemChamarDeNovo(t *testing.T) {
	f := newFixture()
	stored := Result{Output: map[string]any{"status": float64(200)}, Effect: EffectSummary{Summary: "HTTP 200"}}
	f.effects.effects[testEffectKey] = Effect{Key: testEffectKey, State: EffectDone, Result: stored}

	result, err := f.run(context.Background(), validRequest())

	if err != nil || !reflect.DeepEqual(result, stored) {
		t.Fatalf("Run = %+v, %v", result, err)
	}
	if f.handler.callCount() != 0 || len(f.slots.claims) != 0 {
		t.Fatalf("chamou o conector %d vezes e pediu %d vagas", f.handler.callCount(), len(f.slots.claims))
	}
}

func TestRunnerRunComEfeitoEnviadoSemConclusao(t *testing.T) {
	cases := []struct {
		name         string
		safeToRepeat bool
		idempotency  string
		wantCalls    int
	}{
		{name: "fica incerto sem repetição segura", wantCalls: 0},
		{name: "repete com o cabeçalho de idempotência da conexão", idempotency: "Idempotency-Key", wantCalls: 1},
		{name: "repete com a atividade de repetição segura", safeToRepeat: true, wantCalls: 1},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			f := newFixture()
			f.activity.SafeToRepeat = tc.safeToRepeat
			f.effects.effects[testEffectKey] = Effect{Key: testEffectKey, State: EffectSent}
			request := validRequest()
			request.Connection.IdempotencyHeader = tc.idempotency

			_, err := f.run(context.Background(), request)

			if f.handler.callCount() != tc.wantCalls {
				t.Fatalf("chamou o conector %d vezes, esperava %d", f.handler.callCount(), tc.wantCalls)
			}
			if tc.wantCalls == 0 {
				requireActivityError(t, err, KindUncertain, CodeEffectUncertain)
				return
			}
			if err != nil || !f.effects.marks[0].AllowResend {
				t.Fatalf("Run: %v, enviado %+v", err, f.effects.marks)
			}
		})
	}
}

func TestRunnerRunRecusaOPedidoAntesDoEfeito(t *testing.T) {
	violations := []FieldViolation{{Name: "path", Message: "Campo obrigatório."}}
	cases := []struct {
		name     string
		change   func(f *fixture, request *Request)
		wantCode string
	}{
		{
			name:     "pedido sem workspace",
			change:   func(_ *fixture, request *Request) { request.WorkspaceID = "" },
			wantCode: CodeInvalidRequest,
		},
		{
			name:     "atividade fora do catálogo",
			change:   func(_ *fixture, request *Request) { request.Activity.Version = 2 },
			wantCode: CodeUnknownActivity,
		},
		{
			name:     "atividade sem conector",
			change:   func(f *fixture, _ *Request) { f.handlers = map[ActivityRef]ActivityHandler{} },
			wantCode: CodeUnsupportedActivity,
		},
		{
			name:     "conexão de outro tipo",
			change:   func(_ *fixture, request *Request) { request.Connection.Type = ConnectionEmail },
			wantCode: CodeConnectionMismatch,
		},
		{
			name: "entrada fora do esquema",
			change: func(f *fixture, _ *Request) {
				f.activity.Input = validatorFunc(func(map[string]any) []FieldViolation { return violations })
			},
			wantCode: CodeInvalidInput,
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			f := newFixture()
			request := validRequest()
			tc.change(f, &request)

			_, err := f.run(context.Background(), request)

			activityErr := requireActivityError(t, err, KindFailed, tc.wantCode)
			if tc.wantCode == CodeInvalidInput && !reflect.DeepEqual(activityErr.Fields, violations) {
				t.Fatalf("campos %+v", activityErr.Fields)
			}
			if f.handler.callCount() != 0 || len(f.effects.marks) != 0 || len(f.slots.claims) != 0 {
				t.Fatal("agiu antes de recusar o pedido")
			}
		})
	}
}

func TestRunnerRunFalhaTransitoriaAntesDeAChamadaSair(t *testing.T) {
	storeDown := errors.New("tabela indisponível")
	cases := []struct {
		name      string
		change    func(f *fixture)
		ctx       func() (context.Context, context.CancelFunc)
		wantCode  string
		wantMarks int
	}{
		{name: "leitura do efeito falha", change: func(f *fixture) { f.effects.readErrs = []error{storeDown} }, wantCode: CodeStoreUnavailable},
		{name: "vaga indisponível", change: func(f *fixture) { f.slots.acquireErr = storeDown }, wantCode: CodeStoreUnavailable},
		{name: "conexão no limite", change: func(f *fixture) { f.slots.full = true }, wantCode: CodeNoSlot},
		{name: "janela por minuto cheia", change: func(f *fixture) { f.rates.full = true }, wantCode: CodeRateLimited},
		{name: "janela por minuto indisponível", change: func(f *fixture) { f.rates.err = storeDown }, wantCode: CodeStoreUnavailable},
		{name: "gravação do enviado falha", change: func(f *fixture) { f.effects.sentErr = storeDown }, wantCode: CodeStoreUnavailable, wantMarks: 1},
		{
			name:   "prazo esgotado antes da chamada",
			change: func(*fixture) {},
			ctx: func() (context.Context, context.CancelFunc) {
				return context.WithDeadline(context.Background(), testNow.Add(time.Second))
			},
			wantCode: CodeDeadlineExhausted,
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			f := newFixture()
			tc.change(f)
			ctx := context.Background()
			if tc.ctx != nil {
				var cancel context.CancelFunc
				ctx, cancel = tc.ctx()
				defer cancel()
			}

			_, err := f.run(ctx, validRequest())

			requireActivityError(t, err, KindTransient, tc.wantCode)
			if f.handler.callCount() != 0 || len(f.effects.marks) != tc.wantMarks {
				t.Fatalf("chamou o conector %d vezes e gravou %d enviados", f.handler.callCount(), len(f.effects.marks))
			}
		})
	}
}

func TestRunnerRunQuandoOutraTentativaGravouOEnviadoAntes(t *testing.T) {
	stored := okResult()
	cases := []struct {
		name     string
		other    Effect
		readErrs []error
		wantKind Kind
		wantCode string
	}{
		{name: "devolve a saída que a outra concluiu", other: Effect{State: EffectDone, Result: stored}},
		{name: "fica incerto com a outra ainda enviando", other: Effect{State: EffectSent}, wantKind: KindUncertain, wantCode: CodeEffectUncertain},
		{name: "falha transitória se a releitura falha", other: Effect{State: EffectSent}, readErrs: []error{nil, errors.New("indisponível")}, wantKind: KindTransient, wantCode: CodeStoreUnavailable},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			f := newFixture()
			f.effects.readErrs = tc.readErrs
			f.effects.beforeMarkSent = func(effects map[string]Effect) { effects[testEffectKey] = tc.other }

			result, err := f.run(context.Background(), validRequest())

			if f.handler.callCount() != 0 {
				t.Fatal("chamou o conector no conflito")
			}
			if tc.wantCode == "" {
				if err != nil || !reflect.DeepEqual(result, stored) {
					t.Fatalf("Run = %+v, %v", result, err)
				}
				return
			}
			requireActivityError(t, err, tc.wantKind, tc.wantCode)
		})
	}
}

func TestRunnerRunClassificaAFalhaDoConector(t *testing.T) {
	cases := []struct {
		name        string
		callErr     error
		idempotency string
		wantKind    Kind
		wantCode    string
		wantState   EffectState
	}{
		{
			name:     "chamada que não saiu repete e desfaz o enviado",
			callErr:  &CallError{Outcome: CallNotSent, Code: "dns_failed", Message: "Destino não encontrado."},
			wantKind: KindTransient, wantCode: "dns_failed", wantState: EffectAbsent,
		},
		{
			name:     "recusa do destino é definitiva",
			callErr:  &CallError{Outcome: CallRefused, Code: "http_client_error", Message: "O destino respondeu 404."},
			wantKind: KindFailed, wantCode: "http_client_error", wantState: EffectSent,
		},
		{
			name:     "sem resposta fica incerto",
			callErr:  &CallError{Outcome: CallUnanswered, Code: "http_timeout", Message: "O destino não respondeu no prazo."},
			wantKind: KindUncertain, wantCode: "http_timeout", wantState: EffectSent,
		},
		{
			name:        "sem resposta repete com idempotência",
			callErr:     &CallError{Outcome: CallUnanswered, Code: "http_timeout", Message: "O destino não respondeu no prazo."},
			idempotency: "Idempotency-Key",
			wantKind:    KindTransient, wantCode: "http_timeout", wantState: EffectSent,
		},
		{
			name:     "erro sem classificação vale como sem resposta",
			callErr:  errors.New("conexão caiu"),
			wantKind: KindUncertain, wantCode: CodeCallUnanswered, wantState: EffectSent,
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			f := newFixture()
			f.handler.execute = func(context.Context, Request) (Result, error) { return Result{}, tc.callErr }
			request := validRequest()
			request.Connection.IdempotencyHeader = tc.idempotency

			_, err := f.run(context.Background(), request)

			activityErr := requireActivityError(t, err, tc.wantKind, tc.wantCode)
			if !errors.Is(err, tc.callErr) {
				t.Fatalf("erro %v sem a causa do conector", err)
			}
			var call *CallError
			if errors.As(tc.callErr, &call) && activityErr.Message != call.Message {
				t.Fatalf("mensagem %q, esperava a do conector %q", activityErr.Message, call.Message)
			}
			if state := f.effects.stateOf(testEffectKey); state != tc.wantState {
				t.Fatalf("efeito %q, esperava %q", state, tc.wantState)
			}
			if len(f.slots.released) != 1 {
				t.Fatalf("vagas liberadas %+v", f.slots.released)
			}
		})
	}
}

func TestRunnerRunMantemOEnviadoQuandoNaoConsegueDesfazer(t *testing.T) {
	f := newFixture()
	f.effects.clearErr = errors.New("indisponível")
	f.handler.execute = func(context.Context, Request) (Result, error) {
		return Result{}, &CallError{Outcome: CallNotSent, Code: "dns_failed", Message: "Destino não encontrado."}
	}

	_, err := f.run(context.Background(), validRequest())

	requireActivityError(t, err, KindTransient, "dns_failed")
	if !errors.Is(err, f.effects.clearErr) || f.effects.stateOf(testEffectKey) != EffectSent {
		t.Fatalf("erro %v, efeito %q", err, f.effects.stateOf(testEffectKey))
	}
}

func TestRunnerRunAvisaOPassoQueFalhaSemMudarOResultado(t *testing.T) {
	cases := []struct {
		name   string
		change func(f *fixture)
		want   Step
	}{
		{name: "gravação do concluído", change: func(f *fixture) { f.effects.doneErr = errors.New("indisponível") }, want: StepRecordDone},
		{name: "liberação da vaga", change: func(f *fixture) { f.slots.releaseErr = errors.New("indisponível") }, want: StepReleaseSlot},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			f := newFixture()
			tc.change(f)

			result, err := f.run(context.Background(), validRequest())

			if err != nil || !reflect.DeepEqual(result, okResult()) {
				t.Fatalf("Run = %+v, %v", result, err)
			}
			if steps := f.monitor.failedSteps(); !reflect.DeepEqual(steps, []Step{tc.want}) {
				t.Fatalf("passos avisados %v, esperava %v", steps, tc.want)
			}
		})
	}
}

func TestRunnerRunGravaOConcluidoMesmoComOCtxCancelado(t *testing.T) {
	f := newFixture()
	ctx, cancel := context.WithCancel(context.Background())
	f.handler.execute = func(context.Context, Request) (Result, error) {
		cancel()
		return okResult(), nil
	}

	_, err := f.run(ctx, validRequest())

	if err != nil || f.effects.doneCtxErr != nil || f.effects.stateOf(testEffectKey) != EffectDone {
		t.Fatalf("Run: %v; ctx da gravação: %v", err, f.effects.doneCtxErr)
	}
}

func TestNewRunnerExigeAsPortas(t *testing.T) {
	_, err := NewRunner(RunnerDeps{})

	if err == nil {
		t.Fatal("aceitou as portas vazias")
	}
	for _, missing := range []string{"catálogo", "registro de efeitos", "vagas", "janela por minuto", "monitor", "relógio", "dono da vaga"} {
		if !strings.Contains(err.Error(), missing) {
			t.Errorf("erro %q sem %q", err, missing)
		}
	}
}

func TestNewRunnerExigeUmConectorPorAtividadeDoCatalogo(t *testing.T) {
	f := newFixture()
	deps := f.deps()
	deps.Handlers = nil

	_, err := NewRunner(deps)

	if err == nil || !strings.Contains(err.Error(), "http.request.v1 sem conector") {
		t.Fatalf("NewRunner: %v", err)
	}
}

func TestNewRunnerAceitaAsPortasCompletas(t *testing.T) {
	runner, err := NewRunner(newFixture().deps())

	if err != nil || runner == nil {
		t.Fatalf("NewRunner = %v, %v", runner, err)
	}
}
