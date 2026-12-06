import type { BoardLane } from '../model/board';
import type { BoardIntent } from './board-intents';

export interface LanesArrangement {
  readonly before: readonly BoardLane[];
  readonly after: readonly BoardLane[];
}

interface MovedItem {
  readonly id: string;
  /** Posição do item na ordem nova. */
  readonly index: number;
}

function withoutItem(ids: readonly string[], id: string): readonly string[] {
  return ids.filter((other) => other !== id);
}

function sameOrder(
  first: readonly string[],
  second: readonly string[],
): boolean {
  if (first.length !== second.length) {
    return false;
  }
  for (let index = 0; index < first.length; index += 1) {
    if (first[index] !== second[index]) {
      return false;
    }
  }
  return true;
}

/** O item que mudou de lugar entre duas ordens dos mesmos itens: tirado dele, o resto fica igual. */
function movedItem(
  before: readonly string[],
  after: readonly string[],
): MovedItem | null {
  if (before.length !== after.length || sameOrder(before, after)) {
    return null;
  }
  for (let index = 0; index < after.length; index += 1) {
    const id = after[index];
    if (sameOrder(withoutItem(before, id), withoutItem(after, id))) {
      return { id, index };
    }
  }
  return null;
}

function cardIds(lane: BoardLane): readonly string[] {
  return lane.cards.map((card) => card.id);
}

function laneOfCard(
  lanes: readonly BoardLane[],
  cardId: string,
): string | null {
  for (const lane of lanes) {
    if (lane.cards.some((card) => card.id === cardId)) {
      return lane.id;
    }
  }
  return null;
}

function cardMoveIn(
  lane: BoardLane,
  cardId: string,
): Extract<BoardIntent, { kind: 'move-card' }> {
  const ids = cardIds(lane);
  const index = ids.indexOf(cardId);
  const beforeCardId = ids[index + 1];
  return { kind: 'move-card', cardId, columnId: lane.id, beforeCardId };
}

/** O card que entrou numa coluna em que não estava. */
function cardChangingLane(arrangement: LanesArrangement): BoardIntent | null {
  for (const lane of arrangement.after) {
    for (const card of lane.cards) {
      const previousLane = laneOfCard(arrangement.before, card.id);
      if (previousLane !== null && previousLane !== lane.id) {
        return cardMoveIn(lane, card.id);
      }
    }
  }
  return null;
}

/** O card que mudou de lugar dentro da própria coluna. */
function cardReordered(arrangement: LanesArrangement): BoardIntent | null {
  for (const lane of arrangement.after) {
    const previous = arrangement.before.find((other) => other.id === lane.id);
    if (!previous) {
      continue;
    }
    const moved = movedItem(cardIds(previous), cardIds(lane));
    if (moved !== null) {
      return cardMoveIn(lane, moved.id);
    }
  }
  return null;
}

/**
 * O comando de um arraste ou de um passo pelo teclado, a partir das colunas de antes e de depois: a coluna que mudou
 * de lugar ou o card que mudou de coluna ou de posição, antes do card que ficou logo depois dele (sem ele, no fim).
 * `null` quando nada mudou de lugar.
 */
export function moveIntentOf(
  arrangement: LanesArrangement,
): BoardIntent | null {
  const laneOrder = movedItem(
    arrangement.before.map((lane) => lane.id),
    arrangement.after.map((lane) => lane.id),
  );
  if (laneOrder !== null) {
    return {
      kind: 'move-column',
      columnId: laneOrder.id,
      index: laneOrder.index,
    };
  }
  return cardChangingLane(arrangement) ?? cardReordered(arrangement);
}
