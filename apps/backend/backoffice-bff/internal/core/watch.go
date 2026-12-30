package core

import (
	"context"
	"errors"
	"fmt"
	"maps"
	"slices"
	"sync"
)

// WHY: a partida a frio de um dono (de 5 a 7 s medidos no Floci) derruba
// algumas consultas seguidas com o prazo curto do canal; cinco seguidas, com o
// descanso entre elas cerca de 40 s, já não são partida a frio.
const maxConsecutiveFailures = 5

// WHY: uma consulta por dono ao mesmo tempo; o teto explícito impede que um
// dono novo multiplique as consultas simultâneas de cada conexão.
const changeQueryConcurrency = 4

type NoticeKind int

const (
	NoticeReady NoticeKind = iota + 1
	NoticeChange
	NoticeReset
	NoticeProgress
)

// Notice é um aviso da conexão ao painel, com o ponto de retomada depois dele:
// o cursor de cada dono. NoticeProgress só move o ponto de retomada.
type Notice struct {
	Kind     NoticeKind
	Owner    ChangeOwner
	Change   Change
	ResumeAt map[ChangeOwner]string
}

// Round é o resultado de uma rodada: os avisos na ordem em que saem, os donos
// que recusaram a leitura e saíram da conexão, e se algum dono tem mais itens
// para ler já, sem esperar o ciclo.
type Round struct {
	Notices   []Notice
	Forbidden []ChangeOwner
	MoreNow   bool
}

// Watch acompanha, para uma conexão, o registro de mudanças dos donos dos
// recursos que a tela pediu. Não guarda nada entre conexões: o ponto de
// retomada vai em cada aviso e volta no pedido seguinte.
type Watch struct {
	logs        map[ChangeOwner]ChangeLog
	workspaceID string
	watched     []WatchedResource
	owners      []ChangeOwner
	cursors     map[ChangeOwner]string
	announced   map[ChangeOwner]string
	failures    map[ChangeOwner]int
	resting     map[ChangeOwner]int
}

// NewWatch prepara a conexão. resumeFrom traz os cursores do ponto de
// retomada; o dono sem cursor começa do fim do registro, e o cursor de um dono
// que a tela não pediu é descartado.
func NewWatch(logs map[ChangeOwner]ChangeLog, workspaceID string, watched []WatchedResource, resumeFrom map[ChangeOwner]string) *Watch {
	owners := ownersOf(watched)
	cursors := make(map[ChangeOwner]string, len(owners))
	for _, owner := range owners {
		if cursor := resumeFrom[owner]; cursor != "" {
			cursors[owner] = cursor
		}
	}
	return &Watch{
		logs:        logs,
		workspaceID: workspaceID,
		watched:     watched,
		owners:      owners,
		cursors:     cursors,
		announced:   maps.Clone(cursors),
		failures:    make(map[ChangeOwner]int, len(owners)),
		resting:     make(map[ChangeOwner]int, len(owners)),
	}
}

func ownersOf(watched []WatchedResource) []ChangeOwner {
	var owners []ChangeOwner
	for _, owner := range changeOwners {
		needed := slices.ContainsFunc(watched, func(resource WatchedResource) bool {
			return slices.Contains(resource.owners(), owner)
		})
		if needed {
			owners = append(owners, owner)
		}
	}
	return owners
}

// Open faz a rodada de abertura: o aviso ready sai depois dos cursores de quem
// começa do fim e antes dos itens de quem retoma.
//
// NOTE: com ErrUnauthenticated nada muda na conexão, e a rodada pode ser
// repetida com o token renovado.
func (w *Watch) Open(ctx context.Context, accessToken string) (Round, error) {
	return w.poll(ctx, accessToken, true)
}

// Next faz uma rodada do ciclo. ErrUnauthenticated e ErrChangesUnavailable
// encerram a conexão; os avisos da rodada que falhou por ErrChangesUnavailable
// ainda saem.
func (w *Watch) Next(ctx context.Context, accessToken string) (Round, error) {
	return w.poll(ctx, accessToken, false)
}

func (w *Watch) poll(ctx context.Context, accessToken string, opening bool) (Round, error) {
	replies := w.fetchAll(ctx, accessToken)
	if err := ctx.Err(); err != nil {
		return Round{}, err
	}
	for _, reply := range replies {
		if errors.Is(reply.err, ErrUnauthenticated) {
			return Round{}, ErrUnauthenticated
		}
	}
	round := w.apply(replies, opening)
	return round, w.unavailable(replies)
}

// ownerReply é a resposta de um dono numa rodada. started indica a consulta
// sem cursor, que só traz o fim do registro; reset, a consulta que recomeçou do
// fim porque o cursor venceu.
type ownerReply struct {
	owner   ChangeOwner
	started bool
	reset   bool
	page    ChangePage
	err     error
}

func (w *Watch) fetchAll(ctx context.Context, accessToken string) []ownerReply {
	owners := w.awakeOwners()
	replies := make([]ownerReply, len(owners))
	slots := make(chan struct{}, changeQueryConcurrency)
	var queries sync.WaitGroup
	for i, owner := range owners {
		slots <- struct{}{}
		queries.Go(func() {
			defer func() { <-slots }()
			replies[i] = w.fetch(ctx, accessToken, owner)
		})
	}
	queries.Wait()
	return replies
}

func (w *Watch) awakeOwners() []ChangeOwner {
	awake := make([]ChangeOwner, 0, len(w.owners))
	for _, owner := range w.owners {
		if w.resting[owner] == 0 {
			awake = append(awake, owner)
		}
	}
	return awake
}

func (w *Watch) fetch(ctx context.Context, accessToken string, owner ChangeOwner) ownerReply {
	changeLog := w.logs[owner]
	after := w.cursors[owner]
	page, err := changeLog.ChangesAfter(ctx, accessToken, w.workspaceID, after)
	if after != "" && errors.Is(err, ErrChangesCursorExpired) {
		page, err = changeLog.ChangesAfter(ctx, accessToken, w.workspaceID, "")
		return ownerReply{owner: owner, reset: err == nil, page: page, err: err}
	}
	return ownerReply{owner: owner, started: after == "", page: page, err: err}
}

func (w *Watch) apply(replies []ownerReply, opening bool) Round {
	var round Round
	w.passRestingRound()
	for _, reply := range replies {
		if reply.started && reply.err == nil {
			w.cursors[reply.owner] = reply.page.Cursor
		}
	}
	if opening {
		w.announce(&round, Notice{Kind: NoticeReady})
	}
	for _, reply := range replies {
		w.applyReply(&round, reply)
	}
	if deliveredChanges(replies) && !maps.Equal(w.cursors, w.announced) {
		w.announce(&round, Notice{Kind: NoticeProgress})
	}
	return round
}

func (w *Watch) applyReply(round *Round, reply ownerReply) {
	switch {
	case errors.Is(reply.err, ErrChangesForbidden):
		w.owners = slices.DeleteFunc(w.owners, func(owner ChangeOwner) bool { return owner == reply.owner })
		round.Forbidden = append(round.Forbidden, reply.owner)
	case reply.err != nil:
		w.recordFailure(reply.owner)
	case reply.started:
		w.failures[reply.owner] = 0
	case reply.reset:
		w.failures[reply.owner] = 0
		w.cursors[reply.owner] = reply.page.Cursor
		w.announce(round, Notice{Kind: NoticeReset, Owner: reply.owner})
	default:
		w.failures[reply.owner] = 0
		w.deliver(round, reply.owner, reply.page)
		round.MoreNow = round.MoreNow || reply.page.HasMore
	}
}

func (w *Watch) passRestingRound() {
	for owner, rounds := range w.resting {
		w.resting[owner] = max(rounds-1, 0)
	}
}

// WHY: a consulta que o canal abandona no prazo não para a função do dono, e a
// seguinte abre outra instância a frio. O descanso dobra a cada falha seguida
// (1, 2, 4 e 8 rodadas) para a partida terminar antes da nova consulta, sem
// atrasar os outros donos (ADR 0045).
func (w *Watch) recordFailure(owner ChangeOwner) {
	w.failures[owner]++
	w.resting[owner] = 1 << (w.failures[owner] - 1)
}

// WHY: só o último aviso da página leva o cursor do fim dela; se a conexão
// cair no meio da página, a retomada relê a página inteira, e nenhum item se
// perde. Item de outro recurso só avança o cursor.
func (w *Watch) deliver(round *Round, owner ChangeOwner, page ChangePage) {
	wanted := w.wanted(owner, page.Changes)
	for i, change := range wanted {
		if i == len(wanted)-1 {
			w.cursors[owner] = page.Cursor
		}
		w.announce(round, Notice{Kind: NoticeChange, Owner: owner, Change: change})
	}
	w.cursors[owner] = page.Cursor
}

func (w *Watch) wanted(owner ChangeOwner, changes []Change) []Change {
	var wanted []Change
	for _, change := range changes {
		covered := slices.ContainsFunc(w.watched, func(resource WatchedResource) bool {
			return resource.covers(owner, change.Scope)
		})
		if covered {
			wanted = append(wanted, change)
		}
	}
	return wanted
}

func (w *Watch) announce(round *Round, notice Notice) {
	notice.ResumeAt = maps.Clone(w.cursors)
	w.announced = notice.ResumeAt
	round.Notices = append(round.Notices, notice)
}

func deliveredChanges(replies []ownerReply) bool {
	for _, reply := range replies {
		if reply.err == nil && !reply.started && !reply.reset && len(reply.page.Changes) > 0 {
			return true
		}
	}
	return false
}

func (w *Watch) unavailable(replies []ownerReply) error {
	var failures []error
	for _, reply := range replies {
		if reply.err != nil && w.failures[reply.owner] >= maxConsecutiveFailures {
			failures = append(failures, fmt.Errorf("%w: %s: %w", ErrChangesUnavailable, reply.owner, reply.err))
		}
	}
	return errors.Join(failures...)
}
