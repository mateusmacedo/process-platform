import type { RunReservation } from '../board-service/execution-port';
import { applyMilestone, closeCardRun } from '../board-service/run-reactions';
import type {
  ActivationRecord,
  AssigneeRecord,
  ClosingCause,
  JsonObject,
  OutcomeKind,
  RunRecord,
  TaskRecord,
} from './records';
import type { ScriptStep, ScriptStop } from './run-scripts';
import { keepPassedData } from './step-data';
import { stepFormOf } from './step-forms';
import type { ExecutionWorld } from './world';

const TASK_ID_SEPARATOR = '.';
const ANYONE: AssigneeRecord = { kind: 'anyone', id: null };
/** O rótulo de cada desfecho, como o `run` o devolve no fim que não declara um. */
const OUTCOME_LABELS: Readonly<Record<OutcomeKind, string>> = {
  completed: 'Concluído',
  rejected: 'Recusado',
  cancelled: 'Cancelado',
  expired: 'Expirado',
  other: 'Outro',
};

interface RunAt {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
}

function documentOf({ world, run }: RunAt): JsonObject {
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

function stepOf(entry: string | ScriptStep): ScriptStep {
  return typeof entry === 'string' ? { step: entry } : entry;
}

interface StepOpening extends RunAt {
  readonly scripted: ScriptStep;
}

/** A etapa que espera uma pessoa: a tarefa nasce aberta no `task`, com o formulário do bloco. */
function openTask({ world, run, scripted }: StepOpening): ActivationRecord {
  const activationId = `activation-${world.nextNumber()}`;
  const taskId = `${run.runId}${TASK_ID_SEPARATOR}${activationId}`;
  const form = stepFormOf({
    document: documentOf({ world, run }),
    step: scripted.step,
  });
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
    assignee: scripted.assignee ?? ANYONE,
    claim: null,
    dueAt: scripted.dueAt ?? null,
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
    },
  });
  return {
    activationId,
    taskId,
    step: scripted.step,
    stepName: form.stepName,
    waiting: 'person',
    milestone: null,
  };
}

interface MilestoneReach extends StepOpening {
  readonly milestone: string;
}

/** O marco: o `run` pede ao `board` levar o card, e o `board` responde na hora; a etapa não fica aberta. */
function reachMilestone({
  world,
  run,
  scripted,
  milestone,
}: MilestoneReach): void {
  const activationId = `activation-${world.nextNumber()}`;
  world.record({
    run,
    type: 'card.milestone-requested.v1',
    body: { activationId, milestone, step: scripted.step },
  });
  const moved = applyMilestone({
    world: world.board,
    cardId: run.cardId,
    milestone,
  });
  world.record({
    run,
    type: 'run.milestone-settled.v1',
    body: {
      activationId,
      milestone,
      result: moved ? 'applied' : 'refused',
      reason: moved
        ? null
        : 'O vínculo não leva o card a outra coluna neste marco.',
    },
  });
}

interface StopEntry extends RunAt {
  readonly stop: number;
}

function stopsOf({ world, run }: RunAt): readonly ScriptStop[] {
  return world.scriptOf(run.processId).stops;
}

/** Abre a parada do roteiro: as tarefas e os marcos dela; sem parada, a execução termina pelo fim do desenho. */
function enterStop({ world, run, stop }: StopEntry): void {
  const stops = stopsOf({ world, run });
  const entries = stops[stop];
  if (entries === undefined) {
    const outcome = world.scriptOf(run.processId).outcome ?? 'completed';
    closeRun({ world, run, cause: 'completed', outcome });
    return;
  }
  const activations: ActivationRecord[] = [];
  for (const entry of entries) {
    const scripted = stepOf(entry);
    keepPassedData({ world, run, scripted });
    const current = world.run(run.runId);
    if (scripted.milestone === undefined) {
      activations.push(openTask({ world, run: current, scripted }));
    } else {
      reachMilestone({
        world,
        run: current,
        scripted,
        milestone: scripted.milestone,
      });
    }
  }
  const entered = world.saveRun({ ...world.run(run.runId), stop, activations });
  if (activations.length === 0) {
    enterStop({ world, run: entered, stop: stop + 1 });
  }
}

export interface RunBeginning {
  readonly world: ExecutionWorld;
  readonly reservation: RunReservation;
}

/** Começa a execução reservada pelo `board`: o fato de início e a primeira parada do roteiro. */
export function beginRun({ world, reservation }: RunBeginning): void {
  const { runId, card, binding, trigger, actor } = reservation;
  const process = world.processes.find(binding.processId);
  const run = world.addRun({
    runId,
    cardId: card.id,
    boardId: card.boardId,
    processId: binding.processId,
    processVersion: binding.processVersion,
    processName: process?.name ?? null,
    bindingKey: binding.bindingKey,
    bindingVersion: binding.version,
    milestones: binding.milestones.map((milestone) => milestone.milestone),
    trigger,
    startedBy: actor,
    startedAt: new Date().toISOString(),
    lifecycle: 'active',
    activations: [],
    pending: null,
    closing: null,
    data: {},
    stop: 0,
  });
  world.record({
    run,
    type: 'run.started.v1',
    body: {
      cardId: card.id,
      boardId: card.boardId,
      processId: binding.processId,
      processVersion: binding.processVersion,
      bindingKey: binding.bindingKey,
      bindingVersion: binding.version,
      trigger,
    },
  });
  enterStop({ world, run, stop: 0 });
}

export interface RunClosing extends RunAt {
  readonly cause: ClosingCause;
  readonly outcome?: OutcomeKind;
  readonly reason?: string | null;
}

/** Fecha as tarefas que ainda esperavam a pessoa: a execução acabou, e elas deixam de valer. */
function closeOpenTasks({ world, run }: RunAt): void {
  for (const task of world.tasks) {
    const pending = task.state === 'open' || task.state === 'blocked';
    if (task.runId === run.runId && pending) {
      world.saveTask({ ...task, state: 'closed' });
    }
  }
}

/** O fim da execução (`run.closed.v1`): a execução fecha, as tarefas abertas fecham e o `board` libera o card. */
export function closeRun(closing: RunClosing): void {
  const { world, run, cause, outcome, reason = null } = closing;
  const outcomeRecord =
    outcome === undefined
      ? null
      : { kind: outcome, label: OUTCOME_LABELS[outcome] };
  const closed = world.saveRun({
    ...world.run(run.runId),
    lifecycle: 'closed',
    activations: [],
    pending: null,
    closing: {
      cause,
      outcome: outcomeRecord,
      reason,
      closedAt: new Date().toISOString(),
    },
  });
  closeOpenTasks({ world, run: closed });
  world.record({
    run: closed,
    type: 'run.closed.v1',
    body: {
      cardId: closed.cardId,
      boardId: closed.boardId,
      cause,
      outcome: outcomeRecord,
      reason,
    },
  });
  closeCardRun({
    world: world.board,
    cardId: closed.cardId,
    runId: closed.runId,
    completed: cause === 'completed',
  });
}

export interface StepResolution extends RunAt {
  readonly task: TaskRecord;
  readonly exits: readonly string[];
}

/** A etapa resolvida (`run.step-decided.v1`) sai das em curso; sem nenhuma em curso, abre a parada seguinte. */
export function resolveStep({ world, run, task, exits }: StepResolution): void {
  const activation = run.activations.find(
    (candidate) => candidate.taskId === task.taskId,
  );
  world.record({
    run,
    type: 'run.step-decided.v1',
    body: {
      activationId: activation?.activationId ?? null,
      step: task.step,
      stepName: task.stepName,
      exits: [...exits],
    },
  });
  const activations = run.activations.filter(
    (candidate) => candidate.taskId !== task.taskId,
  );
  const remaining = world.saveRun({ ...run, activations });
  if (activations.length === 0) {
    enterStop({ world, run: remaining, stop: remaining.stop + 1 });
  }
}
