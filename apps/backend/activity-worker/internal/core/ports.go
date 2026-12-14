package core

import (
	"context"
	"errors"
	"time"
)

// ActivityHandler executa uma atividade contra o destino da conexão: é o
// conector (HTTP, e-mail). O prazo e o cancelamento vêm do ctx. A falha da
// chamada volta como *CallError, que diz o que se sabe do efeito; qualquer
// outro erro, inclusive o do ctx cancelado, vale como chamada sem resposta.
// Por isso o conector que desiste antes de a chamada sair devolve CallNotSent.
type ActivityHandler interface {
	Execute(ctx context.Context, request Request) (Result, error)
}

// EffectSent quer dizer que a chamada pode ter saído; EffectDone, que a saída
// está gravada.
type EffectState string

const (
	EffectAbsent EffectState = ""
	EffectSent   EffectState = "sent"
	EffectDone   EffectState = "done"
)

type Effect struct {
	Key    string
	State  EffectState
	SentAt time.Time
	DoneAt time.Time
	Result Result
}

// SentMark grava o efeito como enviado. Sem AllowResend, só grava se a chave
// não existe ou se o enviado é desta mesma tentativa (Attempt, o dono da
// vaga); com ele, também sobre um efeito enviado e não concluído.
//
// WHY: a retentativa interna de um cliente, depois de uma gravação que deu
// certo, não pode ser confundida com outra tentativa da mesma chave.
type SentMark struct {
	Key         string
	Attempt     string
	At          time.Time
	AllowResend bool
}

// ErrEffectConflict: outra tentativa da mesma chave gravou antes.
var ErrEffectConflict = errors.New("effect_conflict")

// EffectStore é o registro de efeitos do worker.
//
// WHY: o enviado é gravado antes da chamada e o concluído depois; a nova
// tentativa que acha enviado sem concluído não sabe se o efeito aconteceu.
// ClearSent desfaz o enviado quando a chamada comprovadamente não saiu, para a
// repetição não virar incerta à toa.
type EffectStore interface {
	Read(ctx context.Context, key string) (Effect, error)
	MarkSent(ctx context.Context, mark SentMark) error
	ClearSent(ctx context.Context, key string) error
	MarkDone(ctx context.Context, key string, result Result, at time.Time) error
}

type SlotKey struct {
	WorkspaceID  string
	ConnectionID string
}

// SlotClaim pede uma vaga livre ou vencida em Now, até Until.
type SlotClaim struct {
	Key      SlotKey
	Capacity int
	Holder   string
	Now      time.Time
	Until    time.Time
}

type Lease struct {
	Key    SlotKey
	Index  int
	Holder string
}

// SlotPool limita as chamadas simultâneas por conexão; só o dono renova e
// libera a vaga. Acquire devolve false quando todas estão ocupadas e no prazo.
type SlotPool interface {
	Acquire(ctx context.Context, claim SlotClaim) (Lease, bool, error)
	Renew(ctx context.Context, lease Lease, until time.Time) error
	Release(ctx context.Context, lease Lease) error
}

// RateClaim pede uma chamada na janela de um minuto da conexão que começa em
// Window, com até Limit chamadas na janela.
type RateClaim struct {
	WorkspaceID  string
	ConnectionID string
	Window       time.Time
	Limit        int
}

// RateWindow conta as chamadas por conexão em janelas de um minuto, entre
// todas as réplicas. Take devolve false quando a janela já chegou ao limite.
type RateWindow interface {
	Take(ctx context.Context, claim RateClaim) (bool, error)
}

const rateWindow = time.Minute

// WHY: a repetição da janela cheia espera o minuto seguinte com uma folga,
// para não chegar antes da virada pelo relógio de outra réplica.
const rateRetrySlack = time.Second

type Step string

const (
	StepRenewLease  Step = "renew_lease"
	StepRecordDone  Step = "record_done"
	StepReleaseSlot Step = "release_slot"
)

// Monitor recebe o sinal de vida da execução e as falhas que não mudam o
// resultado; o entrypoint o liga ao heartbeat do motor e ao log.
type Monitor interface {
	Heartbeat(ctx context.Context)
	StepFailed(ctx context.Context, step Step, err error)
}

type Clock interface {
	Now() time.Time
}
