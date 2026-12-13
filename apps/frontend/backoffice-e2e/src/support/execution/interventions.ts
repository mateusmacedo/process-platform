import { ServiceRefusal } from '../service-refusal';
import { beginCancellation } from './cancellation';
import { pauseChildren, resumeChildren } from './child-runs';
import type { InterventionKind, RunRecord } from './records';
import { pauseRun, resumeRun } from './run-pausing';
import type { ExecutionWorld } from './world';

const CONFLICT = 409;
const REQUESTED_FACTS: Readonly<Record<InterventionKind, string>> = {
  cancel: 'run.cancel-requested.v1',
  pause: 'run.pause-requested.v1',
  resume: 'run.resume-requested.v1',
};

export interface InterventionParams {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly kind: InterventionKind;
  readonly reason: string | null;
}

interface Refusal {
  readonly code: string;
  readonly message: string;
}

function refuse({ code, message }: Refusal): never {
  throw new ServiceRefusal({ status: CONFLICT, code, message });
}

interface RequestedIntervention {
  readonly kind: InterventionKind;
  readonly run: RunRecord;
}

/**
 * As recusas do `run` ao pedido: a execução encerrada, a pausa e a retomada da filha (valem na mãe, e as filhas
 * acompanham), a pausa da já pausada e a retomada da que não está.
 */
function requireAccepted({ kind, run }: RequestedIntervention): void {
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    refuse({ code: 'run_closed', message: 'A execução já terminou.' });
  }
  if (kind !== 'cancel' && run.parentRunId !== undefined) {
    refuse({
      code: 'run_is_child',
      message:
        'Esta é uma execução filha: pausar e retomar valem na execução mãe.',
    });
  }
  if (kind === 'pause' && run.lifecycle === 'paused') {
    refuse({ code: 'run_paused', message: 'A execução já está pausada.' });
  }
  if (kind === 'resume' && run.lifecycle !== 'paused') {
    refuse({
      code: 'run_not_paused',
      message: 'A execução não está pausada.',
    });
  }
}

/**
 * O motor atende o pedido na hora: a pausa, a retomada ou o cancelamento, com os fatos na linha do tempo. A pausa e a
 * retomada chegam às filhas em andamento; o cancelamento desfaz as etapas concluídas que têm compensação, uma por vez, e
 * só então fecha a execução (veja `beginCancellation`).
 */
function applyIntervention(params: InterventionParams): void {
  const { world, runId, kind } = params;
  const run = world.run(runId);
  if (kind === 'cancel') {
    beginCancellation({ world, run });
    return;
  }
  if (kind === 'pause') {
    pauseChildren({ world, run });
    pauseRun({ world, run });
    return;
  }
  resumeRun({ world, run });
  resumeChildren({ world, run });
}

export interface SafePoint {
  readonly world: ExecutionWorld;
  readonly runId: string;
}

/**
 * O ponto seguro chegou: a pausa pedida que o teste segurou (`world.holdPauses`) é aplicada, com o `run.paused.v1`, e as
 * tarefas abertas passam a bloqueadas.
 */
export function reachSafePoint({ world, runId }: SafePoint): void {
  const { pending } = world.run(runId);
  if (pending?.kind !== 'pause') {
    throw new Error(`A execução ${runId} não tem pausa pedida para aplicar.`);
  }
  applyIntervention({ world, runId, kind: 'pause', reason: pending.reason });
}

/**
 * O pedido de pausar, retomar ou cancelar, como o `run` o aceita: a resposta `202` traz a execução com o pedido
 * pendente, e o motor o atende logo depois, para a tela, ao ler de novo, mostrar a próxima situação. A pausa que o teste
 * segurou fica pedida (`pending.kind: pause` com a execução ativa) até `reachSafePoint`.
 */
export function intervene(params: InterventionParams): RunRecord {
  const { world, runId, kind, reason } = params;
  const run = world.run(runId);
  requireAccepted({ kind, run });
  const requested = world.saveRun({
    ...run,
    lifecycle: kind === 'cancel' ? 'cancelling' : run.lifecycle,
    pending: {
      kind,
      requestedBy: world.actor,
      reason,
      requestedAt: new Date().toISOString(),
    },
  });
  world.record({
    run: requested,
    type: REQUESTED_FACTS[kind],
    body: { reason },
  });
  if (kind === 'pause' && world.holdsPauses) {
    return requested;
  }
  applyIntervention(params);
  return requested;
}
