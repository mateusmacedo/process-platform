package core

import (
	"context"
	"time"
)

// WHY: a vaga vale dois heartbeats a partir de cada renovação e é renovada a
// cada meio heartbeat: uma renovação perdida não a solta, e a vaga de um
// worker que caiu volta em até dois heartbeats.
const (
	leaseHeartbeats  = 2
	renewsPerBeat    = 2
	minRenewInterval = time.Second
)

// WHY: a chamada termina antes do prazo da atividade, para sobrar tempo de
// gravar o concluído e liberar a vaga; sem a margem, uma chamada que usa o
// prazo inteiro some do registro e a repetição a trata como incerta.
const finishMargin = 3 * time.Second

// WHY: gravar o concluído, desfazer o enviado e liberar a vaga valem mesmo
// depois do cancelamento (a gravação serve à próxima tentativa), com prazo
// próprio para não segurar o worker.
const persistTimeout = 5 * time.Second

func leaseDuration(heartbeat time.Duration) time.Duration {
	return leaseHeartbeats * heartbeat
}

func renewInterval(heartbeat time.Duration) time.Duration {
	return max(heartbeat/renewsPerBeat, minRenewInterval)
}

// callBudget é o prazo da chamada: o timeout da atividade, limitado ao prazo
// do ctx menos a margem de encerramento.
func callBudget(ctx context.Context, now time.Time, timeout time.Duration) time.Duration {
	deadline, hasDeadline := ctx.Deadline()
	if !hasDeadline {
		return timeout
	}
	return min(timeout, deadline.Sub(now)-finishMargin)
}

func persistContext(ctx context.Context) (context.Context, context.CancelFunc) {
	return context.WithTimeout(context.WithoutCancel(ctx), persistTimeout)
}

// keepAlive avisa o heartbeat e renova a vaga a cada intervalo, até o stop
// devolvido ser chamado ou o ctx acabar; o stop espera a goroutine sair.
//
// WHY: a renovação que falha não interrompe a chamada em voo, porque
// interromper tornaria o efeito incerto; ela vira aviso pelo Monitor.
func (r *Runner) keepAlive(ctx context.Context, lease Lease, heartbeat time.Duration) func() {
	done := make(chan struct{})
	finished := make(chan struct{})
	go func() {
		defer close(finished)
		ticker := time.NewTicker(renewInterval(heartbeat))
		defer ticker.Stop()
		for {
			select {
			case <-done:
				return
			case <-ctx.Done():
				return
			case <-ticker.C:
				r.beat(ctx, lease, heartbeat)
			}
		}
	}()
	return func() {
		close(done)
		<-finished
	}
}

func (r *Runner) beat(ctx context.Context, lease Lease, heartbeat time.Duration) {
	r.deps.Monitor.Heartbeat(ctx)
	until := r.deps.Clock.Now().Add(leaseDuration(heartbeat))
	if err := r.deps.Slots.Renew(ctx, lease, until); err != nil {
		r.deps.Monitor.StepFailed(ctx, StepRenewLease, err)
	}
}
