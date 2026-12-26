import type {
  ActivationRecord,
  AssigneeRecord,
  ItemRecord,
  JsonObject,
  RunRecord,
  TaskRecord,
} from './records';
import type { InstanceRecord } from './repetition-records';
import type { ScriptStep } from './run-scripts';
import { stepFormOf } from './step-forms';
import type { ExecutionWorld } from './world';

const TASK_ID_SEPARATOR = '.';
const ANYONE: AssigneeRecord = { kind: 'anyone', id: null };

/** A prioridade com que toda tarefa nasce, como no `task`. */
export const DEFAULT_PRIORITY = 5;

export interface RunAt {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
}

/** O desenho da versão publicada em que a execução corre. */
export function documentOf({ world, run }: RunAt): JsonObject {
  const process = world.processes.get(run.processId);
  const version = process.versions.find(
    (candidate) => candidate.number === run.processVersion,
  );
  if (version === undefined) {
    throw new Error(
      `A versão ${run.processVersion} do processo ${run.processId} não está publicada no e2e.`,
    );
  }
  return version.document;
}

export interface StepOpening extends RunAt {
  readonly scripted: ScriptStep;
  /** O item do "para cada" que a tarefa resolve; sem ele, a tarefa é da etapa. */
  readonly item?: ItemRecord;
  /** A instância da etapa que se repete que a tarefa resolve; sem ela, a etapa não se repete. */
  readonly repetition?: InstanceRecord;
}

/** A etapa que espera uma pessoa: a tarefa nasce aberta no `task`, com o formulário do bloco. */
export function openTask({
  world,
  run,
  scripted,
  item,
  repetition,
}: StepOpening): ActivationRecord {
  const activationId = `activation-${world.nextNumber()}`;
  const taskId = `${run.runId}${TASK_ID_SEPARATOR}${activationId}`;
  const form = stepFormOf({
    document: documentOf({ world, run }),
    step: scripted.step,
  });
  const assignee = scripted.assignee ?? ANYONE;
  const { candidates } = scripted;
  const task: TaskRecord = {
    ...form,
    taskId,
    runId: run.runId,
    cardId: run.cardId,
    boardId: run.boardId,
    processId: run.processId,
    processVersion: run.processVersion,
    step: scripted.step,
    state: run.lifecycle === 'paused' ? 'blocked' : 'open',
    initialValues: { ...scripted.initialValues },
    decision: null,
    openedAt: new Date().toISOString(),
    rejection: null,
    assignee,
    candidates: candidates ?? [assignee],
    priority: DEFAULT_PRIORITY,
    claim: null,
    dueAt: scripted.dueAt ?? null,
    item,
    repetition,
  };
  world.addTask(task);
  world.record({
    run,
    type: 'task.dispatched.v1',
    body: {
      taskId,
      activationId,
      step: scripted.step,
      stepName: form.stepName,
      nodeKind: form.nodeKind,
      ...(candidates === undefined ? {} : { candidates }),
      ...(item === undefined ? {} : { item: { ...item } }),
      ...(repetition === undefined ? {} : { repetition: { ...repetition } }),
    },
  });
  return {
    activationId,
    taskId,
    step: scripted.step,
    stepName: form.stepName,
    waiting: 'person',
    milestone: null,
    item,
    repetition,
  };
}
