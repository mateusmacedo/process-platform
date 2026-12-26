import type {
  ProcessStartRecord,
  RunReservation,
} from '../board-service/execution-port';
import { isStopDone } from './ad-hoc-activations';
import { type ItemSettling, settleItem } from './collections';
import type { ActivationRecord, JsonObject, TaskRecord } from './records';
import { settleRepetition } from './repetition-settling';
import { enterStop } from './run-flow';
import type { RunAt } from './task-opening';
import type { ExecutionWorld } from './world';

export interface RunBeginning {
  readonly world: ExecutionWorld;
  readonly reservation: RunReservation;
}

const SYSTEM_ACTOR = 'system';

/** O Início usado no corpo do fato: o gatilho falta no sem gatilho, e o nome do evento falta também no tempo. */
function startBody({
  nodeId,
  name,
  kind,
  eventName,
}: ProcessStartRecord): JsonObject {
  return {
    step: nodeId,
    stepName: name,
    ...(kind === 'none' ? {} : { trigger: kind }),
    ...(eventName === undefined ? {} : { eventName }),
  };
}

/** Começa a execução reservada pelo `board`: o fato de início e a primeira parada do roteiro. */
export function beginRun({ world, reservation }: RunBeginning): void {
  const { runId, card, binding, trigger, start, actor } = reservation;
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
    start,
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
    actor,
  });
  if (start !== undefined) {
    world.record({
      run,
      type: 'run.start-taken.v1',
      body: startBody(start),
      actor: SYSTEM_ACTOR,
    });
  }
  enterStop({ world, run, stop: 0 });
}

export interface StepResolution extends RunAt {
  readonly task: TaskRecord;
  readonly exits: readonly string[];
}

/** As etapas em curso depois da resolvida: o item do "para cada" e a instância que terminaram podem abrir outra. */
function settle(settling: ItemSettling): readonly ActivationRecord[] {
  const { task, others } = settling;
  if (task.repetition !== undefined) {
    return settleRepetition(settling);
  }
  return task.item === undefined ? others : settleItem(settling);
}

/**
 * A etapa resolvida (`run.step-decided.v1`) sai das em curso; o item do "para cada" abre o seguinte da lista, até o
 * teto. Sem nenhuma etapa em curso, abre a parada seguinte.
 */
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
  const others = run.activations.filter(
    (candidate) => candidate.taskId !== task.taskId,
  );
  const activations = settle({ world, run, task, others });
  const remaining = world.saveRun({ ...world.run(run.runId), activations });
  if (isStopDone(activations)) {
    enterStop({ world, run: remaining, stop: remaining.stop + 1 });
  }
}

export interface MilestoneSettling {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly milestone: string;
}

/**
 * O `board` aplicou o marco que esperava vaga (`card.milestone-applied.v1`): o `run` registra o marco aplicado, tira a
 * etapa das em curso e, sem outra em curso, abre a parada seguinte do roteiro.
 */
export function settleWaitingMilestone({
  world,
  runId,
  milestone,
}: MilestoneSettling): void {
  const run = world.run(runId);
  const parked = run.activations.find(
    (candidate) =>
      candidate.waiting === 'milestone' && candidate.milestone === milestone,
  );
  if (parked === undefined) {
    return;
  }
  world.record({
    run,
    type: 'run.milestone-settled.v1',
    body: {
      activationId: parked.activationId,
      milestone,
      result: 'applied',
      reason: null,
    },
  });
  const activations = run.activations.filter(
    (candidate) => candidate.activationId !== parked.activationId,
  );
  const remaining = world.saveRun({ ...run, activations });
  if (isStopDone(activations)) {
    enterStop({ world, run: remaining, stop: remaining.stop + 1 });
  }
}
