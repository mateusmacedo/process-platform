package core

import (
	"context"
	"sort"
	"sync"
	"time"
)

var httpRequestV1 = ActivityRef{Name: "http.request", Version: 1}

type validatorFunc func(input map[string]any) []FieldViolation

func (f validatorFunc) Validate(input map[string]any) []FieldViolation {
	return f(input)
}

func acceptAll(map[string]any) []FieldViolation {
	return nil
}

type fakeCatalog map[ActivityRef]ActivityType

func (c fakeCatalog) Find(ref ActivityRef) (ActivityType, bool) {
	activity, found := c[ref]
	return activity, found
}

func (c fakeCatalog) Refs() []ActivityRef {
	refs := make([]ActivityRef, 0, len(c))
	for ref := range c {
		refs = append(refs, ref)
	}
	sort.Slice(refs, func(i, j int) bool { return refs[i].TaskName() < refs[j].TaskName() })
	return refs
}

type fakeHandler struct {
	mu      sync.Mutex
	calls   int
	execute func(ctx context.Context, request Request) (Result, error)
}

func (h *fakeHandler) Execute(ctx context.Context, request Request) (Result, error) {
	h.mu.Lock()
	h.calls++
	h.mu.Unlock()
	return h.execute(ctx, request)
}

func (h *fakeHandler) callCount() int {
	h.mu.Lock()
	defer h.mu.Unlock()
	return h.calls
}

type fakeEffects struct {
	mu             sync.Mutex
	effects        map[string]Effect
	readErrs       []error
	sentErr        error
	clearErr       error
	doneErr        error
	beforeMarkSent func(effects map[string]Effect)
	marks          []SentMark
	clears         int
	doneCtxErr     error
}

func newFakeEffects() *fakeEffects {
	return &fakeEffects{effects: map[string]Effect{}}
}

func (f *fakeEffects) Read(_ context.Context, key string) (Effect, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	if len(f.readErrs) > 0 {
		err := f.readErrs[0]
		f.readErrs = f.readErrs[1:]
		if err != nil {
			return Effect{}, err
		}
	}
	return f.effects[key], nil
}

func (f *fakeEffects) MarkSent(_ context.Context, mark SentMark) error {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.marks = append(f.marks, mark)
	if f.sentErr != nil {
		return f.sentErr
	}
	if f.beforeMarkSent != nil {
		f.beforeMarkSent(f.effects)
	}
	current := f.effects[mark.Key]
	resendAllowed := current.State == EffectSent && mark.AllowResend
	if current.State != EffectAbsent && !resendAllowed {
		return ErrEffectConflict
	}
	f.effects[mark.Key] = Effect{Key: mark.Key, State: EffectSent, SentAt: mark.At}
	return nil
}

func (f *fakeEffects) ClearSent(_ context.Context, key string) error {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.clears++
	if f.clearErr != nil {
		return f.clearErr
	}
	if f.effects[key].State == EffectSent {
		delete(f.effects, key)
	}
	return nil
}

func (f *fakeEffects) MarkDone(ctx context.Context, key string, result Result, at time.Time) error {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.doneCtxErr = ctx.Err()
	if f.doneErr != nil {
		return f.doneErr
	}
	effect := f.effects[key]
	f.effects[key] = Effect{Key: key, State: EffectDone, SentAt: effect.SentAt, DoneAt: at, Result: result}
	return nil
}

func (f *fakeEffects) stateOf(key string) EffectState {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.effects[key].State
}

type fakeSlots struct {
	mu         sync.Mutex
	acquireErr error
	full       bool
	renewErr   error
	releaseErr error
	claims     []SlotClaim
	renewals   []time.Time
	released   []Lease
}

func (s *fakeSlots) Acquire(_ context.Context, claim SlotClaim) (Lease, bool, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.claims = append(s.claims, claim)
	if s.acquireErr != nil {
		return Lease{}, false, s.acquireErr
	}
	if s.full {
		return Lease{}, false, nil
	}
	return Lease{Key: claim.Key, Index: 0, Holder: claim.Holder}, true, nil
}

func (s *fakeSlots) Renew(_ context.Context, _ Lease, until time.Time) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.renewals = append(s.renewals, until)
	return s.renewErr
}

func (s *fakeSlots) Release(_ context.Context, lease Lease) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.released = append(s.released, lease)
	return s.releaseErr
}

func (s *fakeSlots) renewalCount() int {
	s.mu.Lock()
	defer s.mu.Unlock()
	return len(s.renewals)
}

type fakeRates struct {
	mu     sync.Mutex
	err    error
	full   bool
	claims []RateClaim
}

func (r *fakeRates) Take(_ context.Context, claim RateClaim) (bool, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.claims = append(r.claims, claim)
	if r.err != nil {
		return false, r.err
	}
	return !r.full, nil
}

type fakeMonitor struct {
	mu         sync.Mutex
	heartbeats int
	failed     []Step
}

func (m *fakeMonitor) Heartbeat(context.Context) {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.heartbeats++
}

func (m *fakeMonitor) StepFailed(_ context.Context, step Step, _ error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.failed = append(m.failed, step)
}

func (m *fakeMonitor) failedSteps() []Step {
	m.mu.Lock()
	defer m.mu.Unlock()
	return append([]Step(nil), m.failed...)
}

func (m *fakeMonitor) heartbeatCount() int {
	m.mu.Lock()
	defer m.mu.Unlock()
	return m.heartbeats
}

type fixedClock struct {
	now time.Time
}

func (c fixedClock) Now() time.Time {
	return c.now
}

type systemClock struct{}

func (systemClock) Now() time.Time {
	return time.Now()
}
