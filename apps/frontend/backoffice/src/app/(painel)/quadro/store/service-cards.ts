import type { CardData } from '@/shared/api/board-contract';

import type {
  Board,
  BoardCard,
  BoardLane,
  CardRunRef,
  LanePage,
} from '../model/board';
import { fieldValuesOf } from './card-type-fields';
import { mapLanes } from './service-board';

/** Onde o card entra na coluna dele: no mesmo lugar, no fim, logo antes ou logo depois de outro card. */
export type CardPlacement =
  | { readonly kind: 'keep' }
  | { readonly kind: 'end' }
  | { readonly kind: 'before'; readonly cardId: string }
  | { readonly kind: 'after'; readonly cardId: string };

function runOf(card: CardData): CardRunRef | undefined {
  if (card.runId === null) {
    return undefined;
  }
  return { runId: card.runId, startPending: card.startPending };
}

/**
 * O card do serviço no formato da tela, com a execução reservada e a tarefa delegada como o `board` as guarda; os
 * comentários, os anexos, as relações e o histórico são lidos à parte, quando a tela pede.
 */
export function cardFromService(card: CardData): BoardCard {
  return {
    id: card.id,
    title: card.title,
    description: card.description === '' ? undefined : card.description,
    number: card.number,
    labelIds: card.labelIds,
    dueDate: card.dueDate ?? undefined,
    dueDone: card.dueDone,
    checklist: card.checklist,
    assigneeId: card.assigneeId ?? undefined,
    typeId: card.typeId ?? undefined,
    parentId: card.parentId ?? undefined,
    blockedBy: card.blockedBy,
    fields: fieldValuesOf(card.fields),
    children: card.children,
    relatedCardIds: card.relatedCardIds,
    attachmentCount: card.attachmentCount,
    run: runOf(card),
    delegatedTaskId: card.delegatedTaskId ?? undefined,
    capacityWait: card.capacityWait ?? undefined,
  };
}

interface CardSpot {
  readonly laneId: string;
  readonly index: number;
}

interface CardOnBoardParams {
  readonly board: Board;
  readonly cardId: string;
}

function spotOf({ board, cardId }: CardOnBoardParams): CardSpot | undefined {
  for (const lane of board.lanes) {
    const index = lane.cards.findIndex((card) => card.id === cardId);
    if (index >= 0) {
      return { laneId: lane.id, index };
    }
  }
  return undefined;
}

interface InsertParams {
  readonly cards: readonly BoardCard[];
  readonly card: BoardCard;
  readonly placement: CardPlacement;
  /** Posição que o card tinha na mesma coluna, para `keep`. */
  readonly previousIndex: number | undefined;
}

function insertCard(params: InsertParams): readonly BoardCard[] {
  const { cards, card, placement, previousIndex } = params;
  let at = cards.length;
  if (placement.kind === 'keep' && previousIndex !== undefined) {
    at = previousIndex;
  }
  if (placement.kind === 'before') {
    const before = cards.findIndex((other) => other.id === placement.cardId);
    at = before >= 0 ? before : cards.length;
  }
  if (placement.kind === 'after') {
    const after = cards.findIndex((other) => other.id === placement.cardId);
    at = after >= 0 ? after + 1 : cards.length;
  }
  return [...cards.slice(0, at), card, ...cards.slice(at)];
}

interface CountChangeParams {
  readonly lane: BoardLane;
  readonly delta: number;
}

function countChange({ lane, delta }: CountChangeParams): number | undefined {
  if (lane.cardCount === undefined) {
    return undefined;
  }
  return Math.max(lane.cardCount + delta, 0);
}

export interface PlaceCardParams {
  readonly board: Board;
  readonly card: BoardCard;
  /** Coluna em que o card fica. */
  readonly laneId: string;
  readonly placement: CardPlacement;
}

/**
 * O quadro com o card na coluna dele, no lugar pedido. O card que troca de coluna, ou que chega ao quadro, muda a
 * contagem das colunas, que o serviço mantém e a tela mostra sem ter todos os cards.
 */
export function withCardPlaced(params: PlaceCardParams): Board {
  const { board, card, laneId, placement } = params;
  const spot = spotOf({ board, cardId: card.id });
  const sameLane = spot?.laneId === laneId;
  return mapLanes({
    board,
    update: (lane) => {
      if (lane.id === laneId) {
        const rest = lane.cards.filter((other) => other.id !== card.id);
        const cards = insertCard({
          cards: rest,
          card,
          placement,
          previousIndex: sameLane ? spot?.index : undefined,
        });
        return {
          ...lane,
          cards,
          cardCount: sameLane
            ? lane.cardCount
            : countChange({ lane, delta: 1 }),
        };
      }
      if (lane.id === spot?.laneId) {
        return {
          ...lane,
          cards: lane.cards.filter((other) => other.id !== card.id),
          cardCount: countChange({ lane, delta: -1 }),
        };
      }
      return lane;
    },
  });
}

export interface ServiceCardParams {
  readonly board: Board;
  readonly card: CardData;
}

export interface WithCardParams extends ServiceCardParams {
  readonly placement: CardPlacement;
}

/** O quadro com o card como o serviço o devolveu, na coluna que ele diz. */
export function withCard({ board, card, placement }: WithCardParams): Board {
  return withCardPlaced({
    board,
    card: cardFromService(card),
    laneId: card.columnId,
    placement,
  });
}

/** O quadro com o card relido, só se ele já está na tela; o card de uma página ainda não lida fica de fora. */
export function withKnownCard({ board, card }: ServiceCardParams): Board {
  if (spotOf({ board, cardId: card.id }) === undefined) {
    return board;
  }
  return withCard({ board, card, placement: { kind: 'keep' } });
}

export type CardTreeParams = CardOnBoardParams;

/** Os ids do card e dos descendentes dele que estão na tela, pelo pai de cada card lido. */
export function cardTreeIds({
  board,
  cardId,
}: CardTreeParams): ReadonlySet<string> {
  const ids = new Set([cardId]);
  let grew = true;
  while (grew) {
    grew = false;
    for (const lane of board.lanes) {
      for (const card of lane.cards) {
        if (card.parentId && ids.has(card.parentId) && !ids.has(card.id)) {
          ids.add(card.id);
          grew = true;
        }
      }
    }
  }
  return ids;
}

export interface WithoutCardsParams {
  readonly board: Board;
  readonly ids: ReadonlySet<string>;
}

/** O quadro sem os cards, que saem da tela e da contagem das colunas deles. */
export function withoutCards({ board, ids }: WithoutCardsParams): Board {
  return mapLanes({
    board,
    update: (lane) => {
      const cards = lane.cards.filter((card) => !ids.has(card.id));
      const removed = lane.cards.length - cards.length;
      if (removed === 0) {
        return lane;
      }
      return {
        ...lane,
        cards,
        cardCount: countChange({ lane, delta: -removed }),
      };
    },
  });
}

export interface LanePageParams {
  readonly board: Board;
  readonly columnId: string;
  /** Cards lidos; somados aos que a coluna já mostra, sem repetir. */
  readonly cards: readonly CardData[];
  readonly page: LanePage;
}

/** O quadro com mais uma página lida da coluna, ou só com a situação nova da leitura dela. */
export function withLanePage(params: LanePageParams): Board {
  const { board, columnId, cards, page } = params;
  return mapLanes({
    board,
    update: (lane) => {
      if (lane.id !== columnId) {
        return lane;
      }
      const known = new Set(lane.cards.map((card) => card.id));
      const added: BoardCard[] = [];
      for (const card of cards) {
        if (!known.has(card.id)) {
          added.push(cardFromService(card));
        }
      }
      return { ...lane, cards: [...lane.cards, ...added], page };
    },
  });
}

/** O quadro com a primeira página da coluna lida de novo no lugar dos cards que ela mostrava. */
export function withRereadLane(params: LanePageParams): Board {
  const { board, columnId, cards, page } = params;
  return mapLanes({
    board,
    update: (lane) => {
      if (lane.id !== columnId) {
        return lane;
      }
      const read: BoardCard[] = [];
      for (const card of cards) {
        read.push(cardFromService(card));
      }
      return { ...lane, cards: read, page };
    },
  });
}
