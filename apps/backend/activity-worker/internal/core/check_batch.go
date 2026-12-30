package core

import (
	"context"
	"fmt"
	"sync"
	"time"
)

// CheckDeadlineExceeded diz que o prazo do lote acabou antes de o valor ir à
// API.
const CheckDeadlineExceeded = "deadline_exceeded"

const (
	maxBatchItems  = 500
	maxBatchValues = 50
)

// WHY: guardar o veredito e devolver as vagas valem mesmo com o prazo do lote
// esgotado; a folga é uma só para o lote e cabe entre o handler e a Lambda.
const batchCleanupTimeout = time.Second

// CheckItem é um valor a conferir dentro de um lote.
type CheckItem struct {
	ConnectionID string
	Path         string
	Value        string
}

// CheckBatch é o pedido de conferência de vários valores de uma vez.
type CheckBatch struct {
	WorkspaceID string
	PersonID    string
	Purpose     CheckPurpose
	Items       []CheckItem
}

// BatchOutcome traz um resultado por item, na ordem do pedido, e um por valor
// distinto.
type BatchOutcome struct {
	Items           []CheckOutcome
	Distinct        []CheckOutcome
	ReleaseFailures int
}

// TooManyValuesError diz que o lote passou do teto de valores distintos.
type TooManyValuesError struct {
	Count int
	Limit int
}

func (e *TooManyValuesError) Error() string {
	return fmt.Sprintf("too_many_checked_values: %d de %d", e.Count, e.Limit)
}

type batchValue struct {
	request CheckRequest
	call    CheckCall
	outcome CheckOutcome
	done    bool
}

func (v *batchValue) finish(outcome CheckOutcome) {
	v.outcome = outcome
	v.done = true
}

type batchGroup struct {
	values []*batchValue
	leases []Lease
}

// CheckBatch confere os valores distintos do lote. O erro é só ErrInvalidCheck,
// *TooManyValuesError ou ErrCheckLimited; a falha de um valor é o veredito dele.
//
// INVARIANT: o lote conta uma vez no limite da pessoa e uma vez por valor
// chamado na taxa da conexão. As vagas e a taxa são tomadas antes da primeira
// chamada: limite estourado recusa o lote inteiro e nunca vira indisponível.
func (c *Checker) CheckBatch(ctx context.Context, batch CheckBatch) (BatchOutcome, error) {
	values, positions, err := distinctValues(batch)
	if err != nil {
		return BatchOutcome{}, err
	}
	allowed, err := c.deps.People.TakePerson(ctx, PersonClaim{
		PersonID: batch.PersonID,
		Window:   c.deps.Clock.Now().Truncate(rateWindow),
		Limit:    personChecksPerMinute,
	})
	if err != nil {
		for _, value := range values {
			value.finish(unavailable(CheckPersonRateFailed))
		}
		return batchOutcome(values, positions, 0), nil
	}
	if !allowed {
		return BatchOutcome{}, ErrCheckLimited
	}
	c.resolveWithoutCall(ctx, values)
	releaseFailures, err := c.callPending(ctx, batch.Purpose, pendingByConnection(values))
	if err != nil {
		return BatchOutcome{}, err
	}
	return batchOutcome(values, positions, releaseFailures), nil
}

// distinctValues valida o lote inteiro antes de gastar qualquer limite;
// positions diz, por item, qual valor distinto o responde.
func distinctValues(batch CheckBatch) ([]*batchValue, []int, error) {
	if len(batch.Items) == 0 || len(batch.Items) > maxBatchItems {
		return nil, nil, fmt.Errorf("%w: o lote leva de 1 a %d itens", ErrInvalidCheck, maxBatchItems)
	}
	var values []*batchValue
	seen := make(map[CheckItem]int, len(batch.Items))
	positions := make([]int, len(batch.Items))
	for index, item := range batch.Items {
		position, repeated := seen[item]
		if !repeated {
			request := CheckRequest{
				WorkspaceID:  batch.WorkspaceID,
				ConnectionID: item.ConnectionID,
				Path:         item.Path,
				Value:        item.Value,
				PersonID:     batch.PersonID,
				Purpose:      batch.Purpose,
			}
			if err := validateCheck(request); err != nil {
				return nil, nil, err
			}
			position = len(values)
			seen[item] = position
			values = append(values, &batchValue{request: request})
		}
		positions[index] = position
	}
	if len(values) > maxBatchValues {
		return nil, nil, &TooManyValuesError{Count: len(values), Limit: maxBatchValues}
	}
	return values, positions, nil
}

func batchOutcome(values []*batchValue, positions []int, releaseFailures int) BatchOutcome {
	outcome := BatchOutcome{
		Items:           make([]CheckOutcome, len(positions)),
		Distinct:        make([]CheckOutcome, len(values)),
		ReleaseFailures: releaseFailures,
	}
	for index, value := range values {
		outcome.Distinct[index] = value.outcome
	}
	for index, position := range positions {
		outcome.Items[index] = values[position].outcome
	}
	return outcome
}

type connectionRead struct {
	connection Connection
	code       string
}

// resolveWithoutCall responde o que não precisa da API: valor que não cabe no
// caminho, conexão que não serve e, ao preencher, o resultado guardado.
func (c *Checker) resolveWithoutCall(ctx context.Context, values []*batchValue) {
	reads := map[string]connectionRead{}
	for _, value := range values {
		target, ok := FillCheckPath(value.request.Path, value.request.Value)
		if !ok {
			value.finish(CheckOutcome{Verdict: VerdictRefused})
			continue
		}
		read, known := reads[value.request.ConnectionID]
		if !known {
			read.connection, read.code = c.connection(ctx, value.request)
			reads[value.request.ConnectionID] = read
		}
		if read.code != "" {
			value.finish(unavailable(read.code))
			continue
		}
		value.call = CheckCall{WorkspaceID: value.request.WorkspaceID, Connection: read.connection, Target: target}
		if value.request.Purpose != PurposeTyping {
			continue
		}
		if outcome, found := c.cached(ctx, value.cacheKey()); found {
			value.finish(outcome)
		}
	}
}

func (v *batchValue) cacheKey() CacheKey {
	return cacheKeyFor(v.request, v.call)
}

func pendingByConnection(values []*batchValue) []*batchGroup {
	var groups []*batchGroup
	byID := map[string]*batchGroup{}
	for _, value := range values {
		if value.done {
			continue
		}
		group, found := byID[value.request.ConnectionID]
		if !found {
			group = &batchGroup{}
			byID[value.request.ConnectionID] = group
			groups = append(groups, group)
		}
		group.values = append(group.values, value)
	}
	return groups
}

// callPending toma as vagas e a taxa e só então chama a API; devolve quantas
// vagas não conseguiu liberar.
func (c *Checker) callPending(ctx context.Context, purpose CheckPurpose, groups []*batchGroup) (releaseFailures int, err error) {
	defer func() { releaseFailures = c.releaseAll(ctx, groups) }()
	for _, group := range groups {
		if err := c.takeSlots(ctx, purpose, group); err != nil {
			return 0, err
		}
	}
	for _, group := range groups {
		if err := c.takeRates(ctx, purpose, group); err != nil {
			return 0, err
		}
	}
	var workers sync.WaitGroup
	for _, group := range groups {
		c.callGroup(ctx, group, &workers)
	}
	workers.Wait()
	return 0, nil
}

// takeSlots ocupa até a parte da capacidade que a finalidade pode usar; o lote
// segue com as vagas que conseguir e só é limitado sem nenhuma.
func (c *Checker) takeSlots(ctx context.Context, purpose CheckPurpose, group *batchGroup) error {
	connection := group.values[0].call.Connection
	wanted := min(shareFor(purpose, max(connection.Capacity, minCapacity)), len(group.values))
	for len(group.leases) < wanted {
		lease, acquired, err := c.takeSlot(ctx, purpose, group.values[0].call)
		if err != nil {
			if len(group.leases) == 0 {
				for _, value := range group.values {
					value.finish(unavailable(CheckSlotFailed))
				}
			}
			return nil
		}
		if !acquired {
			break
		}
		group.leases = append(group.leases, lease)
	}
	if len(group.leases) == 0 {
		return ErrCheckLimited
	}
	return nil
}

func (c *Checker) takeRates(ctx context.Context, purpose CheckPurpose, group *batchGroup) error {
	for _, value := range group.values {
		if value.done {
			continue
		}
		taken, err := c.takeRate(ctx, purpose, value.call)
		if err != nil {
			value.finish(unavailable(CheckRateFailed))
			continue
		}
		if !taken {
			return ErrCheckLimited
		}
	}
	return nil
}

// callGroup chama a API com um trabalhador por vaga ocupada.
func (c *Checker) callGroup(ctx context.Context, group *batchGroup, workers *sync.WaitGroup) {
	queue := make(chan *batchValue, len(group.values))
	for _, value := range group.values {
		if !value.done {
			queue <- value
		}
	}
	close(queue)
	for range group.leases {
		workers.Add(1)
		go func() {
			defer workers.Done()
			for value := range queue {
				value.finish(c.callValue(ctx, value))
			}
		}()
	}
}

func (c *Checker) callValue(ctx context.Context, value *batchValue) CheckOutcome {
	outcome := unavailable(CheckDeadlineExceeded)
	if ctx.Err() == nil {
		outcome = c.callAPI(ctx, value.call)
	}
	cleanupCtx, cancel := cleanupContext(ctx)
	defer cancel()
	return c.settle(cleanupCtx, value.request.Purpose, value.cacheKey(), outcome)
}

// cleanupContext vale até a folga depois do prazo do lote, e não a folga por
// operação: a tabela lenta não soma um prazo por valor.
func cleanupContext(ctx context.Context) (context.Context, context.CancelFunc) {
	detached := context.WithoutCancel(ctx)
	if deadline, bounded := ctx.Deadline(); bounded {
		return context.WithDeadline(detached, deadline.Add(batchCleanupTimeout))
	}
	return context.WithTimeout(detached, batchCleanupTimeout)
}

func (c *Checker) releaseAll(ctx context.Context, groups []*batchGroup) int {
	cleanupCtx, cancel := cleanupContext(ctx)
	defer cancel()
	failures := 0
	for _, group := range groups {
		for _, lease := range group.leases {
			if err := c.deps.Slots.Release(cleanupCtx, lease); err != nil {
				failures++
			}
		}
	}
	return failures
}
