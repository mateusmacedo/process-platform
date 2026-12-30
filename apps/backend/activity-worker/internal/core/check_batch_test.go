package core

import (
	"context"
	"errors"
	"strconv"
	"strings"
	"sync"
	"testing"
	"time"
)

type batchCaller struct {
	mu       sync.Mutex
	targets  []string
	outcomes map[string]CheckOutcome
	wait     map[string]bool
	inFlight int
	peak     int
}

func (f *batchCaller) Check(ctx context.Context, call CheckCall) CheckOutcome {
	f.mu.Lock()
	f.targets = append(f.targets, call.Target)
	f.inFlight++
	f.peak = max(f.peak, f.inFlight)
	outcome, known := f.outcomes[call.Target]
	wait := f.wait[call.Target]
	f.mu.Unlock()
	defer func() {
		f.mu.Lock()
		defer f.mu.Unlock()
		f.inFlight--
	}()
	if wait {
		<-ctx.Done()
		return CheckOutcome{Verdict: VerdictUnavailable, Code: CheckCallFailed}
	}
	time.Sleep(time.Millisecond)
	if !known {
		return CheckOutcome{Verdict: VerdictAccepted}
	}
	return outcome
}

type batchPeople struct {
	mu      sync.Mutex
	refused bool
	err     error
	claims  []PersonClaim
}

func (f *batchPeople) TakePerson(_ context.Context, claim PersonClaim) (bool, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.claims = append(f.claims, claim)
	return !f.refused, f.err
}

type batchCache struct {
	mu     sync.Mutex
	stored map[CacheKey]Verdict
}

func (f *batchCache) Read(ctx context.Context, key CacheKey, _ time.Time) (Verdict, bool, error) {
	if ctx.Err() != nil {
		return "", false, ctx.Err()
	}
	f.mu.Lock()
	defer f.mu.Unlock()
	verdict, found := f.stored[key]
	return verdict, found, nil
}

func (f *batchCache) Write(ctx context.Context, key CacheKey, verdict Verdict, _ time.Time) error {
	if ctx.Err() != nil {
		return ctx.Err()
	}
	f.mu.Lock()
	defer f.mu.Unlock()
	f.stored[key] = verdict
	return nil
}

// limitedRates aceita até `left` chamadas, como a janela da conexão.
type limitedRates struct {
	mu     sync.Mutex
	left   int
	err    error
	claims []RateClaim
}

func (r *limitedRates) Take(_ context.Context, claim RateClaim) (bool, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.claims = append(r.claims, claim)
	if r.err != nil {
		return false, r.err
	}
	if r.left == 0 {
		return false, nil
	}
	r.left--
	return true, nil
}

// limitedSlots tem `free` vagas por conexão e exige dono diferente em cada.
type limitedSlots struct {
	mu         sync.Mutex
	free       int
	err        error
	claims     []SlotClaim
	holders    map[string]bool
	released   int
	releaseErr error
}

func (s *limitedSlots) Acquire(_ context.Context, claim SlotClaim) (Lease, bool, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.claims = append(s.claims, claim)
	if s.err != nil {
		return Lease{}, false, s.err
	}
	if s.free == 0 || s.holders[claim.Holder] {
		return Lease{}, false, nil
	}
	s.free--
	s.holders[claim.Holder] = true
	return Lease{Key: claim.Key, Holder: claim.Holder}, true, nil
}

func (s *limitedSlots) Renew(context.Context, Lease, time.Time) error { return nil }

func (s *limitedSlots) Release(ctx context.Context, _ Lease) error {
	if ctx.Err() != nil {
		return ctx.Err()
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.free++
	s.released++
	return s.releaseErr
}

type batchSetup struct {
	connections *fakeConnections
	caller      *batchCaller
	people      *batchPeople
	cache       *batchCache
	slots       *limitedSlots
	rates       *limitedRates
	checker     *Checker
}

func newBatchSetup(t *testing.T) *batchSetup {
	t.Helper()
	var holders sync.Mutex
	next := 0
	setup := &batchSetup{
		connections: &fakeConnections{connection: Connection{ID: "c1", Type: ConnectionHTTP, Capacity: 5, RatePerMinute: 60}},
		caller:      &batchCaller{outcomes: map[string]CheckOutcome{}, wait: map[string]bool{}},
		people:      &batchPeople{},
		cache:       &batchCache{stored: map[CacheKey]Verdict{}},
		slots:       &limitedSlots{free: 5, holders: map[string]bool{}},
		rates:       &limitedRates{left: 60},
	}
	checker, err := NewChecker(CheckerDeps{
		Connections: setup.connections,
		Caller:      setup.caller,
		People:      setup.people,
		Cache:       setup.cache,
		Slots:       setup.slots,
		Rates:       setup.rates,
		Clock:       fixedClock{now: time.Date(2026, 12, 30, 10, 0, 30, 0, time.UTC)},
		NewHolderID: func() string {
			holders.Lock()
			defer holders.Unlock()
			next++
			return "h" + strconv.Itoa(next)
		},
	})
	if err != nil {
		t.Fatalf("NewChecker: %v", err)
	}
	setup.checker = checker
	return setup
}

func batchOf(values ...string) CheckBatch {
	batch := CheckBatch{WorkspaceID: "w1", PersonID: "p1", Purpose: PurposeDeciding}
	for _, value := range values {
		batch.Items = append(batch.Items, CheckItem{ConnectionID: "c1", Path: "/cnpj/{valor}", Value: value})
	}
	return batch
}

func numbered(count int) []string {
	values := make([]string, count)
	for index := range values {
		values[index] = "v" + strconv.Itoa(index)
	}
	return values
}

func (s *batchSetup) run(t *testing.T, batch CheckBatch) BatchOutcome {
	t.Helper()
	outcome, err := s.checker.CheckBatch(context.Background(), batch)
	if err != nil {
		t.Fatalf("CheckBatch: %v", err)
	}
	return outcome
}

func verdicts(outcome BatchOutcome) string {
	names := make([]string, len(outcome.Items))
	for index, item := range outcome.Items {
		names[index] = string(item.Verdict)
	}
	return strings.Join(names, ",")
}

func TestLoteDaUmVereditoPorItemSemDerrubarOsOutros(t *testing.T) {
	setup := newBatchSetup(t)
	setup.caller.outcomes["/cnpj/b"] = CheckOutcome{Verdict: VerdictRefused}
	setup.caller.outcomes["/cnpj/c"] = CheckOutcome{Verdict: VerdictUnavailable, Code: CheckCallFailed}

	outcome := setup.run(t, batchOf("a", "b", "c", ".."))

	if got := verdicts(outcome); got != "accepted,refused,unavailable,refused" {
		t.Fatalf("vereditos = %s", got)
	}
	if len(setup.caller.targets) != 3 || len(setup.rates.claims) != 3 {
		t.Errorf("chamadas = %v, taxa = %d", setup.caller.targets, len(setup.rates.claims))
	}
	if setup.slots.free != 5 {
		t.Errorf("vagas não liberadas: %d livres", setup.slots.free)
	}
}

func TestLoteConfereUmaVezOValorRepetido(t *testing.T) {
	setup := newBatchSetup(t)

	outcome := setup.run(t, batchOf("a", "b", "a", "a"))

	if got := verdicts(outcome); got != "accepted,accepted,accepted,accepted" {
		t.Fatalf("vereditos = %s", got)
	}
	if len(outcome.Distinct) != 2 || len(setup.caller.targets) != 2 || len(setup.rates.claims) != 2 {
		t.Errorf("distintos = %d, chamadas = %d, taxa = %d", len(outcome.Distinct), len(setup.caller.targets), len(setup.rates.claims))
	}
}

func TestLoteContaUmaVezNaPessoaECadaValorNaConexao(t *testing.T) {
	setup := newBatchSetup(t)

	setup.run(t, batchOf(numbered(7)...))

	if len(setup.people.claims) != 1 || setup.people.claims[0].Limit != 20 {
		t.Errorf("limite da pessoa = %+v", setup.people.claims)
	}
	if len(setup.rates.claims) != 7 || setup.rates.claims[0].Limit != 60 {
		t.Errorf("taxa da conexão = %d", len(setup.rates.claims))
	}
}

func TestLoteLimitaOParalelismoACapacidade(t *testing.T) {
	cases := map[CheckPurpose]int{PurposeDeciding: 5, PurposeTyping: 2}
	for purpose, share := range cases {
		t.Run(string(purpose), func(t *testing.T) {
			setup := newBatchSetup(t)
			batch := batchOf(numbered(20)...)
			batch.Purpose = purpose

			setup.run(t, batch)

			if setup.caller.peak > share || len(setup.slots.claims) != share {
				t.Fatalf("pico = %d, pedidos de vaga = %d", setup.caller.peak, len(setup.slots.claims))
			}
		})
	}
}

func TestLoteSegueComAsVagasQueSobraram(t *testing.T) {
	setup := newBatchSetup(t)
	setup.slots.free = 1

	outcome := setup.run(t, batchOf(numbered(4)...))

	if got := verdicts(outcome); got != "accepted,accepted,accepted,accepted" {
		t.Fatalf("vereditos = %s", got)
	}
	if setup.caller.peak != 1 || setup.slots.released != 1 {
		t.Errorf("pico = %d, liberadas = %d", setup.caller.peak, setup.slots.released)
	}
}

func TestLoteLimiteEstouradoNuncaEIndisponivelENaoChama(t *testing.T) {
	cases := map[string]func(*batchSetup){
		"pessoa":          func(s *batchSetup) { s.people.refused = true },
		"vagas":           func(s *batchSetup) { s.slots.free = 0 },
		"taxa no meio":    func(s *batchSetup) { s.rates.left = 2 },
		"taxa de partida": func(s *batchSetup) { s.rates.left = 0 },
	}
	for name, arrange := range cases {
		t.Run(name, func(t *testing.T) {
			setup := newBatchSetup(t)
			arrange(setup)

			_, err := setup.checker.CheckBatch(context.Background(), batchOf(numbered(4)...))

			if !errors.Is(err, ErrCheckLimited) || len(setup.caller.targets) != 0 {
				t.Fatalf("err = %v, chamadas = %d", err, len(setup.caller.targets))
			}
			if setup.slots.released != len(setup.slots.holders) {
				t.Errorf("vagas presas: %d de %d", len(setup.slots.holders)-setup.slots.released, len(setup.slots.holders))
			}
		})
	}
}

func TestLoteFalhaDeInfraestruturaViraIndisponivel(t *testing.T) {
	failure := errors.New("falhou")
	cases := map[string]struct {
		arrange func(*batchSetup)
		code    string
	}{
		"limite da pessoa": {func(s *batchSetup) { s.people.err = failure }, CheckPersonRateFailed},
		"process":          {func(s *batchSetup) { s.connections.err = failure }, CheckConnectionFailed},
		"vaga":             {func(s *batchSetup) { s.slots.err = failure }, CheckSlotFailed},
		"taxa":             {func(s *batchSetup) { s.rates.err = failure }, CheckRateFailed},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			setup := newBatchSetup(t)
			c.arrange(setup)

			outcome := setup.run(t, batchOf("a", "b"))

			for _, item := range outcome.Items {
				if item.Verdict != VerdictUnavailable || item.Code != c.code {
					t.Fatalf("item = %+v", item)
				}
			}
			if len(setup.caller.targets) != 0 {
				t.Errorf("chamou a API: %v", setup.caller.targets)
			}
		})
	}
}

func TestLotePrazoEstouradoNoMeioDeixaOQueNaoVoltouIndisponivel(t *testing.T) {
	setup := newBatchSetup(t)
	setup.slots.free = 1
	setup.caller.wait["/cnpj/b"] = true
	setup.cache.stored[CacheKey{WorkspaceID: "w1", ConnectionID: "c1", Path: "/cnpj/{valor}", Value: "d"}] = VerdictRefused
	ctx, cancel := context.WithTimeout(context.Background(), 100*time.Millisecond)
	defer cancel()

	outcome, err := setup.checker.CheckBatch(ctx, batchOf("a", "b", "c", "d"))
	if err != nil {
		t.Fatalf("CheckBatch: %v", err)
	}

	if got := verdicts(outcome); got != "accepted,unavailable,unavailable,refused" {
		t.Fatalf("vereditos = %s", got)
	}
	if outcome.Items[2].Code != CheckDeadlineExceeded || len(setup.caller.targets) != 2 {
		t.Errorf("item = %+v, chamadas = %v", outcome.Items[2], setup.caller.targets)
	}
	if setup.slots.released != 1 {
		t.Errorf("vaga presa depois do prazo")
	}
}

func TestLoteAoPreencherUsaOGuardadoSemGastarTaxa(t *testing.T) {
	setup := newBatchSetup(t)
	batch := batchOf("a", "b")
	batch.Purpose = PurposeTyping
	setup.run(t, batch)

	outcome := setup.run(t, batch)

	if got := verdicts(outcome); got != "accepted,accepted" {
		t.Fatalf("vereditos = %s", got)
	}
	if len(setup.caller.targets) != 2 || len(setup.rates.claims) != 2 {
		t.Errorf("chamadas = %d, taxa = %d", len(setup.caller.targets), len(setup.rates.claims))
	}
}

func TestLotesSimultaneosComOMesmoValorRespondemIgual(t *testing.T) {
	setup := newBatchSetup(t)
	setup.slots.free = 10
	setup.caller.outcomes["/cnpj/a"] = CheckOutcome{Verdict: VerdictRefused}
	var group sync.WaitGroup
	results := make([]string, 2)

	for index := range results {
		group.Add(1)
		go func() {
			defer group.Done()
			outcome, err := setup.checker.CheckBatch(context.Background(), batchOf("a"))
			if err == nil {
				results[index] = verdicts(outcome)
			}
		}()
	}
	group.Wait()

	if results[0] != "refused" || results[1] != "refused" || len(setup.cache.stored) != 1 {
		t.Fatalf("resultados = %v, guardados = %v", results, setup.cache.stored)
	}
}

func TestLoteRecusaPedidoInvalidoSemGastarLimite(t *testing.T) {
	cases := map[string]func(*CheckBatch){
		"vazio":         func(b *CheckBatch) { b.Items = nil },
		"sem workspace": func(b *CheckBatch) { b.WorkspaceID = "" },
		"sem pessoa":    func(b *CheckBatch) { b.PersonID = "" },
		"finalidade":    func(b *CheckBatch) { b.Purpose = "outra" },
		"um item ruim":  func(b *CheckBatch) { b.Items[1].Path = "https://x/{valor}" },
		"valor vazio":   func(b *CheckBatch) { b.Items[1].Value = " " },
		"itens demais":  func(b *CheckBatch) { b.Items = batchOf(make([]string, 501)...).Items },
	}
	for name, change := range cases {
		t.Run(name, func(t *testing.T) {
			setup := newBatchSetup(t)
			batch := batchOf("a", "b")
			change(&batch)

			_, err := setup.checker.CheckBatch(context.Background(), batch)

			if !errors.Is(err, ErrInvalidCheck) || len(setup.people.claims) != 0 {
				t.Fatalf("err = %v", err)
			}
		})
	}
}

func TestLoteContaAsVagasQueNaoConseguiuLiberar(t *testing.T) {
	setup := newBatchSetup(t)
	setup.slots.releaseErr = errors.New("liberar")

	outcome := setup.run(t, batchOf("a", "b"))

	if outcome.ReleaseFailures != 2 || verdicts(outcome) != "accepted,accepted" {
		t.Fatalf("outcome = %+v", outcome)
	}
}

func TestLoteTetoDeValoresDistintos(t *testing.T) {
	setup := newBatchSetup(t)
	outcome := setup.run(t, batchOf(append(numbered(50), "v0", "v1")...))
	if len(outcome.Distinct) != 50 {
		t.Fatalf("distintos = %d", len(outcome.Distinct))
	}

	_, err := setup.checker.CheckBatch(context.Background(), batchOf(numbered(51)...))

	var tooMany *TooManyValuesError
	if !errors.As(err, &tooMany) || tooMany.Count != 51 || tooMany.Limit != 50 || len(setup.people.claims) != 1 {
		t.Fatalf("err = %v", err)
	}
}
