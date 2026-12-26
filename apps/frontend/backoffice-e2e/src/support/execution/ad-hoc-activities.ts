import { adHocOf, isStopDone } from './ad-hoc-activations';
import type {
  ActivationRecord,
  CandidateRecord,
  FieldRecord,
  RunRecord,
  TaskRecord,
} from './records';
import { enterStop } from './run-flow';
import { FILE_TYPES } from './task-files';
import { DEFAULT_PRIORITY, type RunAt } from './task-opening';
import { refuse } from './waits';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const FILE_MAX_BYTES = 512_000;

/** O que toda atividade avulsa pede de volta: a resposta e um arquivo, os dois opcionais, como no `run`. */
const ANSWER_FIELDS: readonly FieldRecord[] = [
  {
    id: 'answer',
    label: 'Resposta',
    type: 'long-text',
    required: false,
    options: [],
  },
  {
    id: 'file',
    label: 'Arquivo',
    type: 'file',
    required: false,
    options: [],
    file: { types: FILE_TYPES, maxBytes: FILE_MAX_BYTES },
  },
];

export interface AdHocRequest {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly requestId: string;
}

export interface AdHocOpening extends AdHocRequest {
  readonly name: string;
  readonly instructions: string | null;
  readonly dueAt: string | null;
  readonly candidates: readonly CandidateRecord[];
}

export interface AdHocCancelling extends AdHocRequest {
  readonly activationId: string;
}

/** O recibo do pedido, como o `run` o devolve com `202`. */
export interface AdHocReceipt {
  readonly requestId: string;
}

/** As recusas do `run` aos pedidos: só a execução ativa, sem pausa pedida, aceita mexer nas avulsas. */
function requireActive({ world, runId }: AdHocRequest): RunRecord {
  const run = world.run(runId);
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    refuse('run_closed', 'A execução já terminou.');
  }
  if (run.lifecycle === 'paused' || run.pending?.kind === 'pause') {
    refuse('run_paused', 'A execução está pausada.');
  }
  return run;
}

/**
 * Abre a atividade avulsa, como o motor a aplica logo depois do aceite: a ativação `ad-hoc-<n>`, que é o próprio
 * endereço, e a tarefa `ad-hoc` com o que a pessoa escreveu. As etapas do desenho seguem como estão.
 */
export function openAdHoc(opening: AdHocOpening): AdHocReceipt {
  const { world, requestId, name, instructions, dueAt, candidates } = opening;
  const run = requireActive(opening);
  const activationId = `ad-hoc-${world.nextNumber()}`;
  const taskId = `${run.runId}.${activationId}`;
  world.record({
    run,
    type: 'run.ad-hoc-activity-requested.v1',
    body: { requestId, name, instructions, dueAt, candidates },
  });
  world.addTask({
    taskId,
    runId: run.runId,
    cardId: run.cardId,
    boardId: run.boardId,
    processId: run.processId,
    processVersion: run.processVersion,
    step: activationId,
    stepName: name,
    nodeKind: 'ad-hoc',
    resolution: 'complete',
    choices: [],
    exceptions: [],
    fields: ANSWER_FIELDS,
    state: 'open',
    initialValues: {},
    decision: null,
    openedAt: new Date().toISOString(),
    rejection: null,
    assignee: { kind: 'anyone', id: null },
    candidates,
    priority: DEFAULT_PRIORITY,
    claim: null,
    dueAt,
    instructions: instructions ?? undefined,
  });
  world.saveRun({
    ...run,
    activations: [
      ...run.activations,
      {
        activationId,
        taskId,
        step: activationId,
        stepName: name,
        waiting: 'person',
        milestone: null,
        dueAt: dueAt ?? undefined,
      },
    ],
  });
  world.record({
    run,
    type: 'task.dispatched.v1',
    body: { taskId, activationId, step: activationId, stepName: name },
    actor: SYSTEM_ACTOR,
  });
  return { requestId };
}

interface AdHocLeaving extends RunAt {
  readonly activation: ActivationRecord;
}

/** A avulsa saiu; sendo a última, com o desenho já no fim, a execução termina. */
function leave({ world, run, activation }: AdHocLeaving): void {
  const remaining = world.saveRun({
    ...run,
    activations: run.activations.filter(
      (candidate) => candidate.activationId !== activation.activationId,
    ),
  });
  const drawingEnded =
    world.scriptOf(run.processId).stops[run.stop] === undefined;
  if (drawingEnded && isStopDone(remaining.activations)) {
    enterStop({ world, run: remaining, stop: run.stop });
  }
}

/** Cancela a atividade avulsa aberta: a tarefa deixa de valer, sem resposta. */
export function cancelAdHoc(cancelling: AdHocCancelling): AdHocReceipt {
  const { world, requestId, activationId } = cancelling;
  const run = requireActive(cancelling);
  const activation = adHocOf(run).find(
    (candidate) => candidate.activationId === activationId,
  );
  if (activation === undefined || activation.taskId === null) {
    refuse('activation_not_waiting', 'A atividade avulsa já não está aberta.');
  }
  world.record({
    run,
    type: 'run.ad-hoc-activity-cancel-requested.v1',
    body: { requestId, activationId },
  });
  world.saveTask({ ...world.task(activation.taskId), state: 'superseded' });
  world.record({
    run,
    type: 'task.withdrawn.v1',
    body: { taskId: activation.taskId, activationId, reason: 'cancelled' },
    actor: SYSTEM_ACTOR,
  });
  leave({ world, run, activation });
  return { requestId };
}

export interface AdHocCompletion extends RunAt {
  readonly task: TaskRecord;
}

/** A pessoa concluiu a atividade avulsa: a resposta fica no histórico, e nenhum dado das etapas muda. */
export function completeAdHoc({ world, run, task }: AdHocCompletion): void {
  const activation = adHocOf(run).find(
    (candidate) => candidate.taskId === task.taskId,
  );
  if (activation === undefined) {
    throw new Error(`A execução ${run.runId} não tem a avulsa ${task.taskId}.`);
  }
  world.record({
    run,
    type: 'run.step-decided.v1',
    body: {
      activationId: activation.activationId,
      step: task.step,
      stepName: task.stepName,
      exits: [],
    },
  });
  leave({ world, run, activation });
}
