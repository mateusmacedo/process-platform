import type {
  ActivationRecord,
  AssigneeRecord,
  CompensableStep,
  RunRecord,
  TaskRecord,
} from './records';
import { closeRun } from './run-flow';
import { cancelPropagationOf, compensationFor } from './step-settings';
import { DEFAULT_PRIORITY, documentOf, type RunAt } from './task-opening';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const ANYONE: AssigneeRecord = { kind: 'anyone', id: null };

export interface CancellationStep {
  readonly world: ExecutionWorld;
  readonly runId: string;
}

export interface CompensableKeeping extends RunAt {
  /** A tarefa que uma pessoa acabou de concluir, a que a confirmação do incidente concluiu ou a atividade concluída. */
  readonly task: Pick<TaskRecord, 'step' | 'stepName'>;
}

/**
 * A etapa concluída entra na lista de quem tem o que desfazer, na ordem em que concluiu, quando o bloco tem
 * `compensation`; devolve a execução com a lista. Cada conclusão conta uma vez.
 */
export function keepCompensable({
  world,
  run,
  task,
}: CompensableKeeping): RunRecord {
  const compensation = compensationFor({
    document: documentOf({ world, run }),
    step: task.step,
  });
  if (compensation === null) {
    return run;
  }
  const concluded: CompensableStep = {
    step: task.step,
    stepName: task.stepName,
    description: compensation.description,
    assignee: compensation.assignee,
  };
  const current = world.run(run.runId);
  return world.saveRun({
    ...current,
    compensable: [...(current.compensable ?? []), concluded],
  });
}

interface CompensationOpening extends RunAt {
  readonly step: CompensableStep;
}

/** Quem desfaz: o responsável do bloco; sem ele, o responsável do cartão; o cartão sem responsável fica para qualquer membro. */
function undoerOf({ world, run, step }: CompensationOpening): AssigneeRecord {
  if (step.assignee !== null) {
    return step.assignee;
  }
  const card = world.board.cards.find(
    (candidate) => candidate.id === run.cardId,
  );
  return card?.assigneeId ? { kind: 'person', id: card.assigneeId } : ANYONE;
}

/**
 * Abre a compensação da etapa: a ativação `person` `compensation-<n>` no endereço da etapa original, com o nome "Desfazer:
 * <etapa>" e `compensationOf`, e a tarefa `compensation` com o que desfazer como descrição, sem prazo. A etapa sai da
 * lista; a execução segue em cancelamento.
 */
function openCompensation({ world, run, step }: CompensationOpening): void {
  const activationId = `compensation-${world.nextNumber()}`;
  const taskId = `${run.runId}.${activationId}`;
  const stepName = `Desfazer: ${step.stepName}`;
  const undoer = undoerOf({ world, run, step });
  world.addTask({
    taskId,
    runId: run.runId,
    cardId: run.cardId,
    boardId: run.boardId,
    processId: run.processId,
    processVersion: run.processVersion,
    step: step.step,
    stepName,
    nodeKind: 'compensation',
    resolution: 'complete',
    choices: [],
    exceptions: [],
    fields: [],
    state: 'open',
    initialValues: {},
    decision: null,
    openedAt: new Date().toISOString(),
    rejection: null,
    assignee: undoer,
    candidates: [undoer],
    priority: DEFAULT_PRIORITY,
    claim: null,
    dueAt: null,
    description: step.description,
  });
  const activation: ActivationRecord = {
    activationId,
    taskId,
    step: step.step,
    stepName,
    waiting: 'person',
    milestone: null,
    compensationOf: step.step,
  };
  const current = world.saveRun({
    ...run,
    activations: [...run.activations, activation],
    compensable: (run.compensable ?? []).slice(0, -1),
  });
  world.record({
    run: current,
    type: 'run.compensation-started.v1',
    body: {
      runId: run.runId,
      activationId,
      compensationOf: step.step,
      stepName: step.stepName,
    },
    actor: SYSTEM_ACTOR,
  });
  world.record({
    run: current,
    type: 'task.dispatched.v1',
    body: {
      taskId,
      activationId,
      step: step.step,
      stepName,
      nodeKind: 'compensation',
      description: step.description,
    },
    actor: SYSTEM_ACTOR,
  });
}

/** O motivo que a pessoa deu ao cancelar a execução; a filha cancelada junto não tem. */
function cancelReasonOf(run: RunRecord): string | null {
  return run.pending?.kind === 'cancel' ? run.pending.reason : null;
}

/**
 * A execução em cancelamento fecha como cancelada (`run.closed.v1`). Se é filha cancelada junto com a mãe, a mãe é
 * avisada (`run.child-closed.v1`) e segue o cancelamento dela.
 */
function closeCancelled({ world, run }: RunAt): void {
  closeRun({ world, run, cause: 'cancelled', reason: cancelReasonOf(run) });
  if (run.parentRunId === undefined) {
    return;
  }
  const mother = world.run(run.parentRunId);
  if (mother.lifecycle !== 'cancelling') {
    return;
  }
  world.record({
    run: mother,
    type: 'run.child-closed.v1',
    body: {
      runId: mother.runId,
      activationId: run.parentActivationId ?? null,
      childRunId: run.runId,
      cause: 'cancelled',
    },
    actor: SYSTEM_ACTOR,
  });
  proceedCancellation({ world, runId: mother.runId });
}

/**
 * O que a execução em cancelamento faz a seguir, uma coisa de cada vez: espera as filhas canceladas junto fecharem,
 * depois desfaz a última etapa concluída que tem compensação, uma tarefa por vez (a seguinte só abre quando a anterior é
 * concluída), e só então fecha como cancelada. Pode ser chamada de novo sem efeito enquanto algo está em curso.
 */
export function proceedCancellation({ world, runId }: CancellationStep): void {
  const run = world.run(runId);
  const compensating = run.activations.some(
    (activation) => activation.compensationOf !== undefined,
  );
  const awaitsChildren = world
    .childrenOf(runId)
    .some((child) => child.lifecycle === 'cancelling');
  if (run.lifecycle !== 'cancelling' || compensating || awaitsChildren) {
    return;
  }
  const next = run.compensable?.at(-1);
  if (next === undefined) {
    closeCancelled({ world, run });
    return;
  }
  openCompensation({ world, run, step: next });
}

/** As filhas em andamento que o bloco manda cancelar junto (`cancelPropagation` `cancel`, o padrão), já em cancelamento. */
function childrenCancelledWith({ world, run }: RunAt): readonly RunRecord[] {
  const document = documentOf({ world, run });
  const chosen: RunRecord[] = [];
  for (const child of world.childrenOf(run.runId)) {
    const activation = run.activations.find(
      (candidate) => candidate.activationId === child.parentActivationId,
    );
    const policy =
      activation === undefined
        ? 'cancel'
        : cancelPropagationOf({ document, step: activation.step });
    if (child.lifecycle !== 'closed' && policy === 'cancel') {
      chosen.push(world.saveRun({ ...child, lifecycle: 'cancelling' }));
    }
  }
  return chosen;
}

/**
 * O cancelamento da execução (já em `cancelling`): as filhas de `cancel` entram em cancelamento antes, e cada uma desfaz
 * as etapas dela na própria execução; a de `let-finish` segue aberta, com as tarefas dela. A mãe só continua quando as
 * filhas de `cancel` fecham.
 */
export function beginCancellation({ world, run }: RunAt): void {
  for (const child of childrenCancelledWith({ world, run })) {
    beginCancellation({ world, run: child });
  }
  proceedCancellation({ world, runId: run.runId });
}

export interface CompensationCompletion extends RunAt {
  /** A tarefa de compensação que a pessoa acabou de concluir. */
  readonly task: TaskRecord;
}

/** A compensação foi concluída (`run.compensation-completed.v1`): a ativação sai e o cancelamento segue. */
export function completeCompensation({
  world,
  run,
  task,
}: CompensationCompletion): void {
  const activation = run.activations.find(
    (candidate) => candidate.taskId === task.taskId,
  );
  if (activation === undefined) {
    throw new Error(
      `A execução ${run.runId} não tem a compensação ${task.taskId}.`,
    );
  }
  world.record({
    run,
    type: 'run.compensation-completed.v1',
    body: {
      runId: run.runId,
      activationId: activation.activationId,
      compensationOf: activation.compensationOf ?? null,
    },
    actor: SYSTEM_ACTOR,
  });
  world.saveRun({
    ...run,
    activations: run.activations.filter(
      (candidate) => candidate.activationId !== activation.activationId,
    ),
  });
  proceedCancellation({ world, runId: run.runId });
}
