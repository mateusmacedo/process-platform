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

type MoveCardIntent = Extract<BoardIntent, { kind: 'move-card' }>;

interface WithoutItemParams {
  readonly ids: readonly string[];
  readonly id: string;
}

function withoutItem({ ids, id }: WithoutItemParams): readonly string[] {
  return ids.filter((other) => other !== id);
}

interface SameOrderParams {
  readonly first: readonly string[];
  readonly second: readonly string[];
}

function sameOrder({ first, second }: SameOrderParams): boolean {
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

interface OrderChange {
  readonly before: readonly string[];
  readonly after: readonly string[];
}

/** O item que mudou de lugar entre duas ordens dos mesmos itens: tirado dele, o resto fica igual. */
function movedItem({ before, after }: OrderChange): MovedItem | null {
  if (
    before.length !== after.length ||
    sameOrder({ first: before, second: after })
  ) {
    return null;
  }
  for (let index = 0; index < after.length; index += 1) {
    const id = after[index];
    const restBefore = withoutItem({ ids: before, id });
    const restAfter = withoutItem({ ids: after, id });
    if (sameOrder({ first: restBefore, second: restAfter })) {
      return { id, index };
    }
  }
  return null;
}

function cardIds(lane: BoardLane): readonly string[] {
  return lane.cards.map((card) => card.id);
}

interface LaneOfCardParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
}

function laneOfCard({ lanes, cardId }: LaneOfCardParams): string | null {
  for (const lane of lanes) {
    if (lane.cards.some((card) => card.id === cardId)) {
      return lane.id;
    }
  }
  return null;
}

interface CardMoveInParams {
  readonly lane: BoardLane;
  readonly cardId: string;
}

function cardMoveIn({ lane, cardId }: CardMoveInParams): MoveCardIntent {
  const ids = cardIds(lane);
  const index = ids.indexOf(cardId);
  const beforeCardId = ids[index + 1];
  return { kind: 'move-card', cardId, columnId: lane.id, beforeCardId };
}

/** O card que entrou numa coluna em que não estava. */
function cardChangingLane(arrangement: LanesArrangement): BoardIntent | null {
  for (const lane of arrangement.after) {
    for (const card of lane.cards) {
      const previousLane = laneOfCard({
        lanes: arrangement.before,
        cardId: card.id,
      });
      if (previousLane !== null && previousLane !== lane.id) {
        return cardMoveIn({ lane, cardId: card.id });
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
    const moved = movedItem({
      before: cardIds(previous),
      after: cardIds(lane),
    });
    if (moved !== null) {
      return cardMoveIn({ lane, cardId: moved.id });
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
  const laneOrder = movedItem({
    before: arrangement.before.map((lane) => lane.id),
    after: arrangement.after.map((lane) => lane.id),
  });
  if (laneOrder !== null) {
    return {
      kind: 'move-column',
      columnId: laneOrder.id,
      index: laneOrder.index,
    };
  }
  return cardChangingLane(arrangement) ?? cardReordered(arrangement);
}
