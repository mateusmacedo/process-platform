import { ServiceRefusal } from '../service-refusal';
import type { InterventionKind, RunRecord, TaskRecord } from './records';
import { closeRun } from './run-flow';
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

/** As recusas do `run` ao pedido: a execução encerrada, a pausa da já pausada e a retomada da que não está. */
function requireAccepted({ kind, run }: RequestedIntervention): void {
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    refuse({ code: 'run_closed', message: 'A execução já terminou.' });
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

interface TaskStateChange {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  readonly from: TaskRecord['state'];
  readonly to: TaskRecord['state'];
}

/** A pausa bloqueia as tarefas abertas da execução, e a retomada as abre de novo, como o `task` faz. */
function moveTasks({ world, run, from, to }: TaskStateChange): void {
  for (const task of world.tasks) {
    if (task.runId === run.runId && task.state === from) {
      world.saveTask({ ...task, state: to });
    }
  }
}

/** O motor atende o pedido na hora: a pausa, a retomada ou o cancelamento, com os fatos na linha do tempo. */
function applyIntervention(params: InterventionParams): void {
  const { world, runId, kind, reason } = params;
  const run = world.run(runId);
  if (kind === 'cancel') {
    closeRun({ world, run, cause: 'cancelled', reason });
    return;
  }
  const paused = kind === 'pause';
  const changed = world.saveRun({
    ...run,
    lifecycle: paused ? 'paused' : 'active',
    pending: null,
  });
  world.record({
    run: changed,
    type: paused ? 'run.paused.v1' : 'run.resumed.v1',
  });
  moveTasks({
    world,
    run: changed,
    from: paused ? 'open' : 'blocked',
    to: paused ? 'blocked' : 'open',
  });
}

/**
 * O pedido de pausar, retomar ou cancelar, como o `run` o aceita: a resposta `202` traz a execução com o pedido
 * pendente, e o motor o atende logo depois, para a tela, ao ler de novo, mostrar a próxima situação.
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
  applyIntervention(params);
  return requested;
}
