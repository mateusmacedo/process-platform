import type { CardRecord } from './board-service/records';
import type { BoardSeed, CardSeed, ColumnSeed } from './board-service/seeds';
import type { BoardWorld } from './board-service/world';

/** As regras opcionais do quadro, como o `board` as nomeia em `rules`. */
export type BoardRule =
  | 'parentWaitsChildren'
  | 'parentFollowsChildren'
  | 'doneWaitsProcess'
  | 'processEndMovesCard'
  | 'doneWaitsBlockers'
  | 'childInherits';

export interface WithDoneLaneParams {
  readonly seed: BoardSeed;
  readonly laneId: string;
  /** As regras ligadas; as outras ficam desligadas. */
  readonly rules?: readonly BoardRule[];
}

/** O mesmo quadro com a coluna de conclusão escolhida e as regras pedidas ligadas. */
export function withDoneLane({
  seed,
  laneId,
  rules = [],
}: WithDoneLaneParams): BoardSeed {
  return { ...seed, doneColumnId: laneId, rules };
}

function cardSeedOf(entry: string | CardSeed): CardSeed {
  return typeof entry === 'string' ? { title: entry } : entry;
}

export interface WithCardFieldsParams {
  readonly seed: BoardSeed;
  readonly cardId: string;
  /** Os campos que entram no card, por cima dos que ele já tem (`parentId`, `blockedBy`...). */
  readonly fields: Partial<CardSeed>;
}

/** O mesmo quadro com campos a mais num card, como a relação com o pai ou os bloqueadores. */
export function withCardFields({
  seed,
  cardId,
  fields,
}: WithCardFieldsParams): BoardSeed {
  const columns: ColumnSeed[] = [];
  for (const column of seed.columns) {
    const cards: CardSeed[] = [];
    for (const entry of column.cards ?? []) {
      const item = cardSeedOf(entry);
      cards.push(item.id === cardId ? { ...item, ...fields } : item);
    }
    columns.push({ ...column, cards });
  }
  return { ...seed, columns };
}

export interface MoveCardParams {
  readonly seed: BoardSeed;
  readonly cardId: string;
  readonly laneId: string;
}

/** O mesmo quadro com o card no fim de outra coluna. */
export function withCardMoved({
  seed,
  cardId,
  laneId,
}: MoveCardParams): BoardSeed {
  let moved: CardSeed | undefined;
  const columns: ColumnSeed[] = [];
  for (const column of seed.columns) {
    const kept: CardSeed[] = [];
    for (const entry of column.cards ?? []) {
      const item = cardSeedOf(entry);
      if (item.id === cardId) {
        moved = item;
      } else {
        kept.push(item);
      }
    }
    columns.push({ ...column, cards: kept });
  }
  if (moved === undefined) {
    throw new Error(`O quadro semeado não tem o card ${cardId}.`);
  }
  const target = columns.find((column) => column.id === laneId);
  if (target === undefined) {
    throw new Error(`O quadro semeado não tem a coluna ${laneId}.`);
  }
  const placed = moved;
  return {
    ...seed,
    columns: columns.map((column) =>
      column === target
        ? { ...column, cards: [...(column.cards ?? []), placed] }
        : column,
    ),
  };
}

export interface SavedCardParams {
  readonly board: BoardWorld;
  readonly cardId: string;
}

/** O card como o `board` simulado guardou, em qualquer quadro; `undefined` sem ele. */
export function savedCard({
  board,
  cardId,
}: SavedCardParams): CardRecord | undefined {
  return board.cards.find((card) => card.id === cardId);
}

/**
 * A situação do processo do card como está gravada no campo de transição (`running`, `completed`, `cancelled`), ou
 * `undefined` sem processo. Use com `expect.poll` antes de sair do quadro ou de recarregar a página.
 */
export function savedProcessStatus(
  params: SavedCardParams,
): string | undefined {
  const status = savedCard(params)?.legacyProcess?.status;
  return typeof status === 'string' ? status : undefined;
}
