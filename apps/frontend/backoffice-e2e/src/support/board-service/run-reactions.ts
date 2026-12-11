import { bindingVersion } from './bindings';
import { positionIn } from './card-placement';
import type { BoardRecord, CardRecord } from './records';
import type { BoardWorld } from './world';

const TASK_ID_SEPARATOR = '.';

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
}

/** O card no fim da coluna, como a política do `board` leva o card (marco, fim do processo, filho concluído). */
function toColumnEnd({ world, board, card, columnId }: ColumnEnd): CardRecord {
  const position = positionIn({ world, board, columnId, card });
  world.recordActivity({
    card,
    type: 'card.moved.v1',
    body: { fromColumnId: card.columnId, toColumnId: columnId },
  });
  return saveChanged({ world, card, changes: { columnId, position } });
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
  /** A execução terminou por um fim do desenho, e não por cancelamento ou falha. */
  readonly completed: boolean;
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
 * O fim da execução no `board` (`run.closed.v1`): libera a reserva do card, leva o card à conclusão com
 * `processEndMovesCard` e a execução concluída, e desfaz o elo dos filhos que ainda executavam etapas dela.
 */
export function closeCardRun(params: RunClosedParams): void {
  const { world, cardId, runId, completed } = params;
  const card = liveCard({ world, cardId });
  if (card !== undefined && card.run?.runId === runId) {
    const released = saveChanged({ world, card, changes: { run: null } });
    const board = world.boardOf(released);
    const moves =
      completed &&
      board.rules.includes('processEndMovesCard') &&
      board.doneColumnId !== null &&
      released.columnId !== board.doneColumnId;
    if (moves && board.doneColumnId !== null) {
      toColumnEnd({
        world,
        board,
        card: released,
        columnId: board.doneColumnId,
      });
    }
  }
  releaseDelegatedSteps(params);
}

export interface MilestoneParams {
  readonly world: BoardWorld;
  readonly cardId: string;
  readonly milestone: string;
}

/**
 * O marco pedido pelo processo (`card.milestone-requested.v1`): o `board` leva o card para a coluna que o vínculo
 * fixado na reserva liga ao marco. Devolve se o card mudou de coluna.
 */
export function applyMilestone({
  world,
  cardId,
  milestone,
}: MilestoneParams): boolean {
  const card = liveCard({ world, cardId });
  if (card === undefined || card.run === null) {
    return false;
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
    return false;
  }
  toColumnEnd({ world, board, card, columnId: target.columnId });
  return true;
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
