package core

import (
	"context"
	"errors"
	"fmt"
	"strings"
	"time"
	"unicode/utf8"
)

// CheckPurpose diz para que a conferência foi pedida: ao preencher o campo ou
// ao concluir a tarefa.
type CheckPurpose string

const (
	PurposeTyping   CheckPurpose = "typing"
	PurposeDeciding CheckPurpose = "deciding"
)

// Verdict é a resposta da conferência (ADR 0054).
type Verdict string

const (
	VerdictAccepted    Verdict = "accepted"
	VerdictRefused     Verdict = "refused"
	VerdictUnavailable Verdict = "unavailable"
)

// Os códigos dizem em que passo a conferência ficou indisponível; é o que vai
// para o log.
//
// WHY: o erro do cliente HTTP pode citar o endereço montado, que leva o valor;
// só o código sai do núcleo.
const (
	CheckPersonRateFailed   = "person_rate_failed"
	CheckConnectionFailed   = "connection_read_failed"
	CheckConnectionMissing  = "connection_missing"
	CheckConnectionNotHTTP  = "connection_not_http"
	CheckSlotFailed         = "slot_failed"
	CheckRateFailed         = "rate_failed"
	CheckCacheReadFailed    = "cache_read_failed"
	CheckCacheWriteFailed   = "cache_write_failed"
	CheckReleaseFailed      = "release_failed"
	CheckSecretUnavailable  = "secret_unavailable"
	CheckDestinationBlocked = "destination_blocked"
	CheckInvalidConnection  = "invalid_connection"
	CheckCallFailed         = "call_failed"
	CheckUnexpectedStatus   = "unexpected_status"
)

const (
	personChecksPerMinute = 20
	checkCacheLifetime    = 5 * time.Minute
	checkLeaseDuration    = 10 * time.Second
	checkReleaseTimeout   = time.Second
)

// CheckCallTimeout é o prazo da API externa (ADR 0054).
const CheckCallTimeout = 3 * time.Second

var (
	ErrInvalidCheck = errors.New("invalid_input")
	ErrCheckLimited = errors.New("rate_limited")
)

// CheckRequest é o pedido de conferência; o destino nunca vem nele.
type CheckRequest struct {
	WorkspaceID  string
	ConnectionID string
	Path         string
	Value        string
	PersonID     string
	Purpose      CheckPurpose
}

// CheckOutcome é o veredito e, quando algo falhou no caminho, o código do
// passo.
type CheckOutcome struct {
	Verdict Verdict
	Code    string
}

// CheckCall é a chamada à API externa; Target é o caminho já com o valor
// codificado.
type CheckCall struct {
	WorkspaceID string
	Connection  Connection
	Target      string
}

type PersonClaim struct {
	PersonID string
	Window   time.Time
	Limit    int
}

// CacheKey identifica um resultado guardado; o adaptador não grava o valor.
//
// WHY: com o destino na chave, a conexão que troca de servidor não reaproveita
// o veredito do antigo.
type CacheKey struct {
	WorkspaceID  string
	ConnectionID string
	Destination  string
	Path         string
	Value        string
}

// ConnectionCatalog lê a conexão do workspace; found é falso quando ela não
// existe nele.
type ConnectionCatalog interface {
	Connection(ctx context.Context, workspaceID, connectionID string) (Connection, bool, error)
}

// CheckCaller chama a API externa. O código diz por que o veredito é
// indisponível.
type CheckCaller interface {
	Check(ctx context.Context, call CheckCall) CheckOutcome
}

// PersonRate conta as conferências de uma pessoa por minuto.
type PersonRate interface {
	TakePerson(ctx context.Context, claim PersonClaim) (bool, error)
}

type CheckCache interface {
	Read(ctx context.Context, key CacheKey, now time.Time) (Verdict, bool, error)
	Write(ctx context.Context, key CacheKey, verdict Verdict, until time.Time) error
}

type CheckerDeps struct {
	Connections ConnectionCatalog
	Caller      CheckCaller
	People      PersonRate
	Cache       CheckCache
	Slots       SlotPool
	Rates       RateWindow
	Clock       Clock
	NewHolderID func() string
}

// Checker é o caso de uso da conferência de um campo por API.
type Checker struct {
	deps CheckerDeps
}

func NewChecker(deps CheckerDeps) (*Checker, error) {
	required := []struct {
		name    string
		missing bool
	}{
		{"Connections", deps.Connections == nil},
		{"Caller", deps.Caller == nil},
		{"People", deps.People == nil},
		{"Cache", deps.Cache == nil},
		{"Slots", deps.Slots == nil},
		{"Rates", deps.Rates == nil},
		{"Clock", deps.Clock == nil},
		{"NewHolderID", deps.NewHolderID == nil},
	}
	for _, dependency := range required {
		if dependency.missing {
			return nil, fmt.Errorf("checker sem %s", dependency.name)
		}
	}
	return &Checker{deps: deps}, nil
}

// Check confere o valor. O erro é só ErrInvalidCheck ou ErrCheckLimited; toda
// falha a jusante vira veredito indisponível.
//
// WHY: o limite estourado nunca é "indisponível": senão a pessoa passaria um
// valor forçando o limite.
func (c *Checker) Check(ctx context.Context, request CheckRequest) (CheckOutcome, error) {
	if err := validateCheck(request); err != nil {
		return CheckOutcome{}, err
	}
	allowed, err := c.deps.People.TakePerson(ctx, PersonClaim{
		PersonID: request.PersonID,
		Window:   c.deps.Clock.Now().Truncate(rateWindow),
		Limit:    personChecksPerMinute,
	})
	if err != nil {
		return unavailable(CheckPersonRateFailed), nil
	}
	if !allowed {
		return CheckOutcome{}, ErrCheckLimited
	}
	target, ok := FillCheckPath(request.Path, request.Value)
	if !ok {
		return CheckOutcome{Verdict: VerdictRefused}, nil
	}
	connection, code := c.connection(ctx, request)
	if code != "" {
		return unavailable(code), nil
	}
	return c.checkAgainst(ctx, request, CheckCall{WorkspaceID: request.WorkspaceID, Connection: connection, Target: target})
}

func validateCheck(request CheckRequest) error {
	for _, id := range []string{request.WorkspaceID, request.ConnectionID, request.PersonID} {
		if !checkID.MatchString(id) {
			return fmt.Errorf("%w: id fora do formato", ErrInvalidCheck)
		}
	}
	if strings.TrimSpace(request.Value) == "" {
		return fmt.Errorf("%w: valor vazio", ErrInvalidCheck)
	}
	if utf8.RuneCountInString(request.Value) > maxCheckValue || !ValidCheckPath(request.Path) {
		return fmt.Errorf("%w: valor ou caminho fora do limite", ErrInvalidCheck)
	}
	if request.Purpose != PurposeTyping && request.Purpose != PurposeDeciding {
		return fmt.Errorf("%w: finalidade desconhecida", ErrInvalidCheck)
	}
	return nil
}

func (c *Checker) connection(ctx context.Context, request CheckRequest) (Connection, string) {
	connection, found, err := c.deps.Connections.Connection(ctx, request.WorkspaceID, request.ConnectionID)
	switch {
	case err != nil:
		return Connection{}, CheckConnectionFailed
	case !found:
		return Connection{}, CheckConnectionMissing
	case connection.Type != ConnectionHTTP:
		return Connection{}, CheckConnectionNotHTTP
	}
	return connection, ""
}

func (c *Checker) checkAgainst(ctx context.Context, request CheckRequest, call CheckCall) (CheckOutcome, error) {
	key := cacheKeyFor(request, call)
	if request.Purpose == PurposeTyping {
		if outcome, found := c.cached(ctx, key); found {
			return outcome, nil
		}
	}
	outcome, err := c.limitedCall(ctx, request.Purpose, call)
	if err != nil {
		return CheckOutcome{}, err
	}
	return c.settle(ctx, request.Purpose, key, outcome), nil
}

func cacheKeyFor(request CheckRequest, call CheckCall) CacheKey {
	return CacheKey{
		WorkspaceID:  request.WorkspaceID,
		ConnectionID: request.ConnectionID,
		Destination:  call.Connection.Destination,
		Path:         request.Path,
		Value:        request.Value,
	}
}

// settle guarda o veredito da API e, ao concluir com ela fora, usa o guardado.
func (c *Checker) settle(ctx context.Context, purpose CheckPurpose, key CacheKey, outcome CheckOutcome) CheckOutcome {
	if outcome.Verdict != VerdictUnavailable {
		return c.remember(ctx, key, outcome)
	}
	if purpose == PurposeDeciding {
		if cached, found := c.cached(ctx, key); found {
			return CheckOutcome{Verdict: cached.Verdict, Code: outcome.Code}
		}
	}
	return outcome
}

func (c *Checker) cached(ctx context.Context, key CacheKey) (CheckOutcome, bool) {
	verdict, found, err := c.deps.Cache.Read(ctx, key, c.deps.Clock.Now())
	if err != nil {
		return CheckOutcome{Code: CheckCacheReadFailed}, false
	}
	return CheckOutcome{Verdict: verdict}, found
}

func (c *Checker) remember(ctx context.Context, key CacheKey, outcome CheckOutcome) CheckOutcome {
	if err := c.deps.Cache.Write(ctx, key, outcome.Verdict, c.deps.Clock.Now().Add(checkCacheLifetime)); err != nil {
		outcome.Code = CheckCacheWriteFailed
	}
	return outcome
}

// limitedCall ocupa a vaga, conta a chamada e só então chama a API; a ordem é
// a do Runner, para a falta de vaga não gastar a taxa.
func (c *Checker) limitedCall(ctx context.Context, purpose CheckPurpose, call CheckCall) (CheckOutcome, error) {
	lease, acquired, err := c.takeSlot(ctx, purpose, call)
	if err != nil {
		return unavailable(CheckSlotFailed), nil
	}
	if !acquired {
		return CheckOutcome{}, ErrCheckLimited
	}
	outcome, err := c.countedCall(ctx, purpose, call)
	releaseCtx, cancel := context.WithTimeout(context.WithoutCancel(ctx), checkReleaseTimeout)
	defer cancel()
	if releaseErr := c.deps.Slots.Release(releaseCtx, lease); releaseErr != nil && outcome.Code == "" {
		outcome.Code = CheckReleaseFailed
	}
	return outcome, err
}

func (c *Checker) takeSlot(ctx context.Context, purpose CheckPurpose, call CheckCall) (Lease, bool, error) {
	now := c.deps.Clock.Now()
	return c.deps.Slots.Acquire(ctx, SlotClaim{
		Key:      SlotKey{WorkspaceID: call.WorkspaceID, ConnectionID: call.Connection.ID},
		Capacity: shareFor(purpose, max(call.Connection.Capacity, minCapacity)),
		Holder:   "check#" + c.deps.NewHolderID(),
		Now:      now,
		Until:    now.Add(checkLeaseDuration),
	})
}

func (c *Checker) countedCall(ctx context.Context, purpose CheckPurpose, call CheckCall) (CheckOutcome, error) {
	taken, err := c.takeRate(ctx, purpose, call)
	if err != nil {
		return unavailable(CheckRateFailed), nil
	}
	if !taken {
		return CheckOutcome{}, ErrCheckLimited
	}
	return c.callAPI(ctx, call), nil
}

func (c *Checker) takeRate(ctx context.Context, purpose CheckPurpose, call CheckCall) (bool, error) {
	return c.deps.Rates.Take(ctx, RateClaim{
		WorkspaceID:  call.WorkspaceID,
		ConnectionID: call.Connection.ID,
		Window:       c.deps.Clock.Now().Truncate(rateWindow),
		Limit:        shareFor(purpose, call.Connection.CallsPerMinute()),
	})
}

func (c *Checker) callAPI(ctx context.Context, call CheckCall) CheckOutcome {
	callCtx, cancel := context.WithTimeout(ctx, CheckCallTimeout)
	defer cancel()
	return c.deps.Caller.Check(callCtx, call)
}

// shareFor é a parte das vagas ou da taxa que a finalidade pode usar: ao
// preencher, a metade, e nunca menos de 1.
//
// WHY: o resto fica para as atividades do processo; o piso de 1 evita que a
// conexão de capacidade 1 nunca confira ao preencher.
func shareFor(purpose CheckPurpose, total int) int {
	if purpose == PurposeTyping {
		return max(total/2, 1)
	}
	return total
}

func unavailable(code string) CheckOutcome {
	return CheckOutcome{Verdict: VerdictUnavailable, Code: code}
}
