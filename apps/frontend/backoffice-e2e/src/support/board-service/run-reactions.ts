import { bindingVersion } from './bindings';
import {
  nextAdmissible,
  recordWaitEnded,
  startCapacityWait,
  waitsForSlot,
} from './capacity-waits';
import { positionIn } from './card-placement';
import type { BoardRecord, CardRecord } from './records';
import type { BoardWorld } from './world';

const TASK_ID_SEPARATOR = '.';
const ADMITTED = 'admitted';
const RUN_CLOSED = 'run_closed';

interface CardPlacement {
  readonly world: BoardWorld;
  readonly card: CardRecord;
  readonly changes: Partial<CardRecord>;
}

/** Grava o card na revisão seguinte, como cada reação do `board` grava a mudança que fez. */
function saveChanged({ world, card, changes }: CardPlacement): CardRecord {
  return world.saveCard({
    ...card,
    ...changes,
    revision: card.revision + 1,
  });
}

interface ColumnEnd {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly card: CardRecord;
  readonly columnId: string;
  /** O que muda no card junto com o movimento, como a espera que acaba na entrada. */
  readonly changes?: Partial<CardRecord>;
}

/** O card no fim da coluna, como a política do `board` leva o card (marco, fim do processo, filho concluído). */
function toColumnEnd({
  world,
  board,
  card,
  columnId,
  changes = {},
}: ColumnEnd): CardRecord {
  const position = positionIn({ world, board, columnId, card });
  world.recordActivity({
    card,
    type: 'card.moved.v1',
    body: { fromColumnId: card.columnId, toColumnId: columnId },
  });
  return saveChanged({
    world,
    card,
    changes: { ...changes, columnId, position },
  });
}

interface CardKey {
  readonly world: BoardWorld;
  readonly cardId: string;
}

function liveCard({ world, cardId }: CardKey): CardRecord | undefined {
  return world.cards.find(
    (card) => card.id === cardId && card.archived === null,
  );
}

export interface RunClosedParams {
  readonly world: BoardWorld;
  readonly cardId: string;
  readonly runId: string;
}

function releaseDelegatedSteps({ world, runId }: RunClosedParams): void {
  const prefix = `${runId}${TASK_ID_SEPARATOR}`;
  for (const child of world.cards) {
    const holds = child.delegatedTaskId?.startsWith(prefix) === true;
    if (holds && child.archived === null) {
      saveChanged({ world, card: child, changes: { delegatedTaskId: null } });
    }
  }
}

/**
 * O fim da execução no `board` (`run.closed.v1`): libera a reserva do card e a espera por vaga dela, e desfaz o elo dos
 * filhos que ainda executavam etapas dela. Levar o card à conclusão é uma automação do modelo `processEndMovesCard`, e
 * esta simulação não a executa.
 */
export function closeCardRun(params: RunClosedParams): void {
  const { world, cardId, runId } = params;
  const card = liveCard({ world, cardId });
  if (card !== undefined && card.run?.runId === runId) {
    const endsWait = card.capacityWait?.runId === runId;
    if (endsWait) {
      recordWaitEnded({ world, card, outcome: RUN_CLOSED });
    }
    const changes: Partial<CardRecord> = endsWait
      ? { run: null, capacityWait: null }
      : { run: null };
    saveChanged({ world, card, changes });
  }
  releaseDelegatedSteps(params);
}

export interface RunSwapParams {
  readonly world: BoardWorld;
  readonly cardId: string;
  readonly fromRunId: string;
  readonly toRunId: string;
}

/**
 * A troca da reserva na migração (`card.run-swap-requested.v1`): o card passa a reservar a execução nova, com o mesmo
 * vínculo fixado, só se a reserva ainda for a da execução antiga; a repetição não muda nada.
 */
export function swapCardRun(params: RunSwapParams): void {
  const { world, cardId, fromRunId, toRunId } = params;
  const card = liveCard({ world, cardId });
  if (card?.run?.runId !== fromRunId) {
    return;
  }
  saveChanged({
    world,
    card,
    changes: { run: { ...card.run, runId: toRunId } },
  });
}

export interface MilestoneParams {
  readonly world: BoardWorld;
  readonly cardId: string;
  readonly milestone: string;
}

/** O que o `board` fez com o marco: levou o card, não mudou nada ou deixou o card esperando vaga na coluna. */
export type MilestoneOutcome = 'moved' | 'unchanged' | 'waiting';

/**
 * O marco pedido pelo processo (`card.milestone-requested.v1`): o `board` leva o card para a coluna que o vínculo
 * fixado na reserva liga ao marco; com a coluna cheia pelo limite rígido e o vínculo que espera, o card fica onde está,
 * esperando a vaga, e a resposta ao `run` só sai na entrada.
 */
export function applyMilestone({
  world,
  cardId,
  milestone,
}: MilestoneParams): MilestoneOutcome {
  const card = liveCard({ world, cardId });
  if (card === undefined || card.run === null) {
    return 'unchanged';
  }
  const board = world.boardOf(card);
  const binding = bindingVersion({
    board,
    bindingKey: card.run.bindingKey,
    version: card.run.bindingVersion,
  });
  const target = binding?.milestones.find(
    (candidate) => candidate.milestone === milestone,
  );
  if (target === undefined || target.columnId === card.columnId) {
    return 'unchanged';
  }
  const columnId = target.columnId;
  if (binding && waitsForSlot({ world, board, columnId, binding })) {
    startCapacityWait({
      world,
      card,
      columnId,
      milestone,
      runId: card.run.runId,
    });
    return 'waiting';
  }
  toColumnEnd({ world, board, card, columnId });
  return 'moved';
}

interface WaitAdmission {
  readonly world: BoardWorld;
  readonly card: CardRecord;
}

function admitWait({ world, card }: WaitAdmission): void {
  const wait = card.capacityWait;
  if (wait === null) {
    return;
  }
  recordWaitEnded({ world, card, outcome: ADMITTED });
  toColumnEnd({
    world,
    board: world.boardOf(card),
    card,
    columnId: wait.columnId,
    changes: { capacityWait: null },
  });
  world.execution.settleMilestone({
    runId: wait.runId,
    milestone: wait.milestone,
  });
}

/**
 * A vaga aberta admite as esperas da frente de cada fila, uma por vez, como o `board-consumer` e o reconciliador: o
 * card entra no fim da coluna, a espera acaba com `admitted`, e o `run` recebe o marco aplicado e segue.
 */
export function admitCapacityWaits(world: BoardWorld): void {
  let next = nextAdmissible(world);
  while (next !== undefined) {
    admitWait({ world, card: next });
    next = nextAdmissible(world);
  }
}

export interface DelegatedDecisionParams {
  readonly world: BoardWorld;
  readonly taskId: string;
  /** A decisão resolveu a etapa (concluir ou escolher); a exceção acionada só desfaz o elo. */
  readonly resolved: boolean;
}

/**
 * A decisão de uma etapa delegada (`task.decided.v1`): o card filho perde o elo e, com a etapa resolvida, vai junto
 * para a conclusão, como o `FinishDelegatedCard` do `board`.
 */
export function finishDelegatedChild({
  world,
  taskId,
  resolved,
}: DelegatedDecisionParams): void {
  const child = world.cards.find(
    (card) => card.archived === null && card.delegatedTaskId === taskId,
  );
  if (child === undefined) {
    return;
  }
  const unlinked = saveChanged({
    world,
    card: child,
    changes: { delegatedTaskId: null },
  });
  const board = world.boardOf(unlinked);
  const doneColumnId = board.doneColumnId;
  if (resolved && doneColumnId !== null && unlinked.columnId !== doneColumnId) {
    toColumnEnd({ world, board, card: unlinked, columnId: doneColumnId });
  }
}
