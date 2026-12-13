import type { CardData } from '@/shared/api/board-contract';

import type { Board, BoardCard, BoardLane } from '../model/board';

/** O card como o serviço o devolve, com o que o teste mudar. */
export function cardData(overrides: Partial<CardData> = {}): CardData {
  return {
    id: 'k-1',
    boardId: 'b-1',
    columnId: 'todo',
    number: 1,
    code: 'CP-1',
    title: 'Papel',
    description: '',
    typeId: null,
    fields: {},
    labelIds: [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: null,
    attachmentCount: 0,
    parentId: null,
    blockedBy: [],
    relatedCardIds: [],
    children: { total: 0, done: 0 },
    archived: null,
    runId: null,
    startPending: false,
    delegatedTaskId: null,
    capacityWait: null,
    revision: 1,
    ...overrides,
  };
}

export interface LaneParams {
  readonly id: string;
  readonly cards: readonly Partial<BoardCard>[];
  readonly cardCount?: number;
}

/** A coluna com os cards dados, cada um com id e título gerados pela posição. */
export function lane({ id, cards, cardCount }: LaneParams): BoardLane {
  return {
    id,
    title: id,
    cards: cards.map((card, index) => ({
      id: `${id}-${index}`,
      title: `Card ${index}`,
      ...card,
    })),
    cardCount,
  };
}

/** O quadro só com as colunas dadas. */
export function boardOf(...lanes: BoardLane[]): Board {
  return {
    lanes,
    archive: [],
    labels: [],
    nextNumber: 1,
    config: { keyPrefix: 'CP' },
  };
}

export interface IdsOfParams {
  readonly board: Board;
  readonly laneId: string;
}

/** Os ids dos cards da coluna, na ordem da tela. */
export function idsOf({ board, laneId }: IdsOfParams): string[] {
  return board.lanes
    .find((item) => item.id === laneId)
    ?.cards.map((card) => card.id) as string[];
}
