import type {
  BoardDetails,
  BoardRuleName,
  BoardSummary,
  CardData,
  ColumnData,
} from '@/shared/api/board-contract';

import type {
  Board,
  BoardCard,
  BoardCardType,
  BoardLane,
  BoardRules,
  LanePage,
} from '../model/board';

/** Onde o card entra na coluna dele: no mesmo lugar, no fim ou logo antes de outro card. */
export type CardPlacement =
  | { readonly kind: 'keep' }
  | { readonly kind: 'end' }
  | { readonly kind: 'before'; readonly cardId: string };

export const LANE_LOADING: LanePage = { kind: 'loading' };

/** O card do serviço no formato da tela; o que vem nos campos de transição e nos extras chega pela porta depois. */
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
  };
}

function rulesOf(names: readonly BoardRuleName[]): BoardRules {
  const rules: Partial<Record<BoardRuleName, boolean>> = {};
  for (const name of names) {
    rules[name] = true;
  }
  return rules;
}

/** O que a coluna do serviço diz da coluna da tela, sem os cards nem a leitura deles. */
type LaneFields = Omit<BoardLane, 'cards' | 'page'>;

function columnFields(column: ColumnData): LaneFields {
  return {
    id: column.id,
    title: column.name,
    wipLimit: column.wip?.limit,
    wipStrict: column.wip ? column.wip.strict : undefined,
    hidden: column.hidden,
    locked: column.locked,
    cardCount: column.cardCount,
  };
}

/** A coluna da tela, vazia e com a leitura dos cards por fazer. */
export function laneFromColumn(column: ColumnData): BoardLane {
  return { ...columnFields(column), cards: [], page: LANE_LOADING };
}

/** O quadro do serviço no formato da tela, com as colunas sem cards até a leitura de cada uma chegar. */
export function boardFromService(details: BoardDetails): Board {
  return withSummary(
    {
      lanes: details.columns.map(laneFromColumn),
      archive: [],
      labels: [],
      nextNumber: details.cardCount + 1,
      config: {
        keyPrefix: details.codePrefix,
        cardTypes: cardTypesOf(details),
      },
    },
    details,
  );
}

/** O quadro com o que o serviço devolveu dele: prefixo, coluna de conclusão, regras e etiquetas. */
export function withSummary(board: Board, summary: BoardSummary): Board {
  return {
    ...board,
    labels: summary.labels,
    config: {
      ...board.config,
      keyPrefix: summary.codePrefix,
      doneLaneId: summary.doneColumnId ?? undefined,
      rules: rulesOf(summary.rules),
    },
  };
}

/** Os tipos do catálogo no formato da tela; os campos de cada tipo chegam à tela pela porta depois. */
function cardTypesOf(details: BoardDetails): BoardCardType[] {
  const types: BoardCardType[] = [];
  for (const type of details.cardTypes) {
    types.push({ id: type.id, name: type.name, color: type.color });
  }
  return types;
}

/**
 * O quadro com o que o serviço diz agora das colunas, do catálogo e do resumo: as colunas na ordem dele, com os cards
 * já lidos; a coluna que chegou entra por ler, e a que saiu deixa a tela.
 */
export function withLayout(board: Board, details: BoardDetails): Board {
  const known = new Map(board.lanes.map((lane) => [lane.id, lane]));
  const lanes: BoardLane[] = [];
  for (const column of details.columns) {
    const lane = known.get(column.id);
    lanes.push(
      lane ? { ...lane, ...columnFields(column) } : laneFromColumn(column),
    );
  }
  const config = { ...board.config, cardTypes: cardTypesOf(details) };
  return withSummary({ ...board, lanes, config }, details);
}

function mapLanes(board: Board, update: (lane: BoardLane) => BoardLane): Board {
  return { ...board, lanes: board.lanes.map(update) };
}

/** O quadro com a coluna como o serviço a devolveu; os cards e a leitura deles ficam. */
export function withColumn(board: Board, column: ColumnData): Board {
  return mapLanes(board, (lane) =>
    lane.id === column.id ? { ...lane, ...columnFields(column) } : lane,
  );
}

/** O quadro com a coluna nova no fim, já lida, porque nasce sem cards. */
export function withAddedColumn(board: Board, column: ColumnData): Board {
  const lane: BoardLane = {
    ...columnFields(column),
    cards: [],
    page: { kind: 'ready', hasMore: false },
  };
  return { ...board, lanes: [...board.lanes, lane] };
}

export function withoutColumn(board: Board, columnId: string): Board {
  return {
    ...board,
    lanes: board.lanes.filter((lane) => lane.id !== columnId),
  };
}

/** O quadro com a coluna na posição pedida. */
export function withColumnAt(
  board: Board,
  columnId: string,
  index: number,
): Board {
  const moving = board.lanes.find((lane) => lane.id === columnId);
  if (!moving) {
    return board;
  }
  const others = board.lanes.filter((lane) => lane.id !== columnId);
  const at = Math.min(Math.max(index, 0), others.length);
  return {
    ...board,
    lanes: [...others.slice(0, at), moving, ...others.slice(at)],
  };
}

interface CardSpot {
  readonly laneId: string;
  readonly index: number;
}

function spotOf(board: Board, cardId: string): CardSpot | undefined {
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
  return [...cards.slice(0, at), card, ...cards.slice(at)];
}

function countChange(lane: BoardLane, delta: number): number | undefined {
  if (lane.cardCount === undefined) {
    return undefined;
  }
  return Math.max(lane.cardCount + delta, 0);
}

export interface PlaceCardParams {
  readonly card: BoardCard;
  /** Coluna em que o card fica. */
  readonly laneId: string;
  readonly placement: CardPlacement;
}

/**
 * O quadro com o card na coluna dele, no lugar pedido. O card que troca de coluna, ou que chega ao quadro, muda a
 * contagem das colunas, que o serviço mantém e a tela mostra sem ter todos os cards.
 */
export function withCardPlaced(board: Board, params: PlaceCardParams): Board {
  const { card, laneId, placement } = params;
  const spot = spotOf(board, card.id);
  const sameLane = spot?.laneId === laneId;
  return mapLanes(board, (lane) => {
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
        cardCount: sameLane ? lane.cardCount : countChange(lane, 1),
      };
    }
    if (lane.id === spot?.laneId) {
      return {
        ...lane,
        cards: lane.cards.filter((other) => other.id !== card.id),
        cardCount: countChange(lane, -1),
      };
    }
    return lane;
  });
}

/** O quadro com o card como o serviço o devolveu, na coluna que ele diz. */
export function withCard(
  board: Board,
  card: CardData,
  placement: CardPlacement,
): Board {
  return withCardPlaced(board, {
    card: cardFromService(card),
    laneId: card.columnId,
    placement,
  });
}

export interface LanePageParams {
  readonly columnId: string;
  /** Cards lidos; somados aos que a coluna já mostra, sem repetir. */
  readonly cards: readonly CardData[];
  readonly page: LanePage;
}

/** O quadro com mais uma página lida da coluna, ou só com a situação nova da leitura dela. */
export function withLanePage(board: Board, params: LanePageParams): Board {
  const { columnId, cards, page } = params;
  return mapLanes(board, (lane) => {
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
  });
}
