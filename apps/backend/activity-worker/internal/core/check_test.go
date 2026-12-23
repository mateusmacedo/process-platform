package core

import (
	"context"
	"errors"
	"strings"
	"testing"
	"time"
)

type fakeConnections struct {
	connection Connection
	missing    bool
	err        error
}

func (f *fakeConnections) Connection(context.Context, string, string) (Connection, bool, error) {
	return f.connection, !f.missing && f.err == nil, f.err
}

type fakeCaller struct {
	outcome CheckOutcome
	calls   []CheckCall
}

func (f *fakeCaller) Check(ctx context.Context, call CheckCall) CheckOutcome {
	if _, bounded := ctx.Deadline(); !bounded {
		return CheckOutcome{Verdict: VerdictUnavailable, Code: "sem_prazo"}
	}
	f.calls = append(f.calls, call)
	return f.outcome
}

type fakePeople struct {
	refused bool
	err     error
	claims  []PersonClaim
}

func (f *fakePeople) TakePerson(_ context.Context, claim PersonClaim) (bool, error) {
	f.claims = append(f.claims, claim)
	return !f.refused, f.err
}

type fakeCheckCache struct {
	stored   map[CacheKey]Verdict
	readErr  error
	writeErr error
}

func (f *fakeCheckCache) Read(_ context.Context, key CacheKey, _ time.Time) (Verdict, bool, error) {
	verdict, found := f.stored[key]
	return verdict, found, f.readErr
}

func (f *fakeCheckCache) Write(_ context.Context, key CacheKey, verdict Verdict, until time.Time) error {
	if f.writeErr == nil {
		f.stored[key] = verdict
	}
	return f.writeErr
}

type checkSetup struct {
	connections *fakeConnections
	caller      *fakeCaller
	people      *fakePeople
	cache       *fakeCheckCache
	slots       *fakeSlots
	rates       *fakeRates
	checker     *Checker
}

func newCheckSetup(t *testing.T) *checkSetup {
	t.Helper()
	setup := &checkSetup{
		connections: &fakeConnections{connection: Connection{ID: "c1", Type: ConnectionHTTP, Capacity: 5, RatePerMinute: 60}},
		caller:      &fakeCaller{outcome: CheckOutcome{Verdict: VerdictAccepted}},
		people:      &fakePeople{},
		cache:       &fakeCheckCache{stored: map[CacheKey]Verdict{}},
		slots:       &fakeSlots{},
		rates:       &fakeRates{},
	}
	checker, err := NewChecker(CheckerDeps{
		Connections: setup.connections,
		Caller:      setup.caller,
		People:      setup.people,
		Cache:       setup.cache,
		Slots:       setup.slots,
		Rates:       setup.rates,
		Clock:       fixedClock{now: time.Date(2026, 12, 23, 10, 0, 30, 0, time.UTC)},
		NewHolderID: func() string { return "h1" },
	})
	if err != nil {
		t.Fatalf("NewChecker: %v", err)
	}
	setup.checker = checker
	return setup
}

func checkRequestFor(purpose CheckPurpose) CheckRequest {
	return CheckRequest{WorkspaceID: "w1", ConnectionID: "c1", Path: "/cnpj/{valor}", Value: "123", PersonID: "p1", Purpose: purpose}
}

func (s *checkSetup) check(t *testing.T, request CheckRequest) CheckOutcome {
	t.Helper()
	outcome, err := s.checker.Check(context.Background(), request)
	if err != nil {
		t.Fatalf("Check: %v", err)
	}
	return outcome
}

func TestCheckerAceitaEGuardaOResultado(t *testing.T) {
	setup := newCheckSetup(t)

	outcome := setup.check(t, checkRequestFor(PurposeDeciding))

	if outcome.Verdict != VerdictAccepted || len(setup.cache.stored) != 1 {
		t.Fatalf("outcome = %+v, cache = %v", outcome, setup.cache.stored)
	}
	if got := setup.caller.calls[0].Target; got != "/cnpj/123" {
		t.Errorf("target = %q", got)
	}
	if setup.people.claims[0].Limit != 20 {
		t.Errorf("limite por pessoa = %d", setup.people.claims[0].Limit)
	}
	if setup.slots.claims[0].Capacity != 5 || setup.rates.claims[0].Limit != 60 {
		t.Errorf("concluir usa o limite inteiro: %d e %d", setup.slots.claims[0].Capacity, setup.rates.claims[0].Limit)
	}
	if len(setup.slots.released) != 1 {
		t.Errorf("vaga não liberada")
	}
}

func TestCheckerAoPreencherUsaAMetade(t *testing.T) {
	setup := newCheckSetup(t)

	setup.check(t, checkRequestFor(PurposeTyping))

	if setup.slots.claims[0].Capacity != 2 || setup.rates.claims[0].Limit != 30 {
		t.Fatalf("metade = %d e %d", setup.slots.claims[0].Capacity, setup.rates.claims[0].Limit)
	}
}

func TestCheckerAoPreencherNuncaPedeZeroVagas(t *testing.T) {
	setup := newCheckSetup(t)
	setup.connections.connection.Capacity = 1
	setup.connections.connection.RatePerMinute = 1

	setup.check(t, checkRequestFor(PurposeTyping))

	if setup.slots.claims[0].Capacity != 1 || setup.rates.claims[0].Limit != 1 {
		t.Fatalf("piso = %d e %d", setup.slots.claims[0].Capacity, setup.rates.claims[0].Limit)
	}
}

func TestCheckerCacheNasDuasFinalidades(t *testing.T) {
	setup := newCheckSetup(t)
	setup.caller.outcome = CheckOutcome{Verdict: VerdictRefused}
	setup.check(t, checkRequestFor(PurposeDeciding))

	setup.caller.outcome = CheckOutcome{Verdict: VerdictAccepted}
	if got := setup.check(t, checkRequestFor(PurposeTyping)); got.Verdict != VerdictRefused {
		t.Errorf("ao preencher usa o cache: %+v", got)
	}
	if got := setup.check(t, checkRequestFor(PurposeDeciding)); got.Verdict != VerdictAccepted {
		t.Errorf("ao concluir chama a API: %+v", got)
	}
	setup.caller.outcome = CheckOutcome{Verdict: VerdictUnavailable, Code: CheckCallFailed}
	got := setup.check(t, checkRequestFor(PurposeDeciding))
	if got.Verdict != VerdictAccepted || got.Code != CheckCallFailed {
		t.Errorf("com a API fora, usa o cache: %+v", got)
	}
}

func TestCheckerNaoGuardaIndisponivel(t *testing.T) {
	setup := newCheckSetup(t)
	setup.caller.outcome = CheckOutcome{Verdict: VerdictUnavailable, Code: CheckCallFailed}

	got := setup.check(t, checkRequestFor(PurposeDeciding))

	if got.Verdict != VerdictUnavailable || len(setup.cache.stored) != 0 {
		t.Fatalf("outcome = %+v, cache = %v", got, setup.cache.stored)
	}
}

func TestCheckerFalhaDoCacheNaoMudaOVeredito(t *testing.T) {
	setup := newCheckSetup(t)
	setup.cache.readErr = errors.New("leitura")
	setup.cache.writeErr = errors.New("escrita")

	got := setup.check(t, checkRequestFor(PurposeTyping))

	if got.Verdict != VerdictAccepted || got.Code != CheckCacheWriteFailed {
		t.Fatalf("outcome = %+v", got)
	}
}

func TestCheckerIndisponivelSemChamada(t *testing.T) {
	failure := errors.New("falhou")
	cases := map[string]struct {
		arrange func(*checkSetup)
		code    string
	}{
		"limite da pessoa": {func(s *checkSetup) { s.people.err = failure }, CheckPersonRateFailed},
		"process":          {func(s *checkSetup) { s.connections.err = failure }, CheckConnectionFailed},
		"sem conexão":      {func(s *checkSetup) { s.connections.missing = true }, CheckConnectionMissing},
		"conexão e-mail":   {func(s *checkSetup) { s.connections.connection.Type = ConnectionEmail }, CheckConnectionNotHTTP},
		"vaga":             {func(s *checkSetup) { s.slots.acquireErr = failure }, CheckSlotFailed},
		"taxa":             {func(s *checkSetup) { s.rates.err = failure }, CheckRateFailed},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			setup := newCheckSetup(t)
			c.arrange(setup)

			got := setup.check(t, checkRequestFor(PurposeDeciding))

			if got.Verdict != VerdictUnavailable || got.Code != c.code || len(setup.caller.calls) != 0 {
				t.Fatalf("outcome = %+v", got)
			}
		})
	}
}

func TestCheckerFalhaAoLiberarAVagaFicaNoCodigo(t *testing.T) {
	setup := newCheckSetup(t)
	setup.slots.releaseErr = errors.New("liberar")

	if got := setup.check(t, checkRequestFor(PurposeDeciding)); got.Code != CheckReleaseFailed {
		t.Fatalf("outcome = %+v", got)
	}
}

func TestCheckerLimiteEstouradoNuncaEIndisponivel(t *testing.T) {
	cases := map[string]func(*checkSetup){
		"pessoa": func(s *checkSetup) { s.people.refused = true },
		"vagas":  func(s *checkSetup) { s.slots.full = true },
		"taxa":   func(s *checkSetup) { s.rates.full = true },
	}
	for name, arrange := range cases {
		t.Run(name, func(t *testing.T) {
			setup := newCheckSetup(t)
			arrange(setup)

			_, err := setup.checker.Check(context.Background(), checkRequestFor(PurposeDeciding))

			if !errors.Is(err, ErrCheckLimited) || len(setup.caller.calls) != 0 {
				t.Fatalf("err = %v, chamadas = %d", err, len(setup.caller.calls))
			}
		})
	}
}

func TestCheckerRecusaOValorSemChamada(t *testing.T) {
	setup := newCheckSetup(t)
	request := checkRequestFor(PurposeDeciding)
	request.Value = "../segredo"

	got := setup.check(t, request)

	if got.Verdict != VerdictRefused || len(setup.caller.calls) != 0 {
		t.Fatalf("outcome = %+v", got)
	}
}

func TestCheckerRecusaPedidoInvalido(t *testing.T) {
	cases := map[string]func(*CheckRequest){
		"sem workspace": func(r *CheckRequest) { r.WorkspaceID = "" },
		"sem conexão":   func(r *CheckRequest) { r.ConnectionID = " " },
		"sem pessoa":    func(r *CheckRequest) { r.PersonID = "" },
		"valor vazio":   func(r *CheckRequest) { r.Value = "" },
		"valor grande":  func(r *CheckRequest) { r.Value = strings.Repeat("a", 201) },
		"caminho ruim":  func(r *CheckRequest) { r.Path = "https://x/{valor}" },
		"finalidade":    func(r *CheckRequest) { r.Purpose = "outra" },
	}
	for name, change := range cases {
		t.Run(name, func(t *testing.T) {
			setup := newCheckSetup(t)
			request := checkRequestFor(PurposeDeciding)
			change(&request)

			_, err := setup.checker.Check(context.Background(), request)

			if !errors.Is(err, ErrInvalidCheck) || len(setup.people.claims) != 0 {
				t.Fatalf("err = %v", err)
			}
		})
	}
}

func TestNewCheckerExigeCadaDependencia(t *testing.T) {
	if _, err := NewChecker(CheckerDeps{}); err == nil {
		t.Fatal("aceitou sem dependências")
	}
}
