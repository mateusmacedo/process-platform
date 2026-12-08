import type {
  BoardDetails,
  BoardRuleName,
  BoardSummary,
  ColumnData,
} from '@/shared/api/board-contract';

import type { Board, BoardLane, BoardRules, LanePage } from '../model/board';
import { cardTypesOf, legacyBindingsOf } from './service-catalog';

export const LANE_LOADING: LanePage = { kind: 'loading' };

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
  const board: Board = {
    lanes: details.columns.map(laneFromColumn),
    archive: [],
    labels: [],
    nextNumber: details.cardCount + 1,
    config: {
      keyPrefix: details.codePrefix,
      cardTypes: cardTypesOf(details),
    },
  };
  return withSummary({ board, summary: details });
}

export interface WithSummaryParams {
  readonly board: Board;
  readonly summary: BoardSummary;
}

/**
 * O quadro com o que o serviço devolveu dele: prefixo, coluna de conclusão, regras, etiquetas e, do campo de
 * transição, os inícios automáticos e os roteiros de processo.
 */
export function withSummary({ board, summary }: WithSummaryParams): Board {
  const legacy = legacyBindingsOf(summary.legacyBindings);
  return {
    ...board,
    labels: summary.labels,
    processes: legacy.processes,
    config: {
      ...board.config,
      keyPrefix: summary.codePrefix,
      doneLaneId: summary.doneColumnId ?? undefined,
      rules: rulesOf(summary.rules),
      startBindings: legacy.startBindings,
    },
  };
}

export interface WithLayoutParams {
  readonly board: Board;
  readonly details: BoardDetails;
}

/**
 * O quadro com o que o serviço diz agora das colunas, do catálogo e do resumo: as colunas na ordem dele, com os cards
 * já lidos; a coluna que chegou entra por ler, e a que saiu deixa a tela.
 */
export function withLayout({ board, details }: WithLayoutParams): Board {
  const known = new Map(board.lanes.map((lane) => [lane.id, lane]));
  const lanes: BoardLane[] = [];
  for (const column of details.columns) {
    const lane = known.get(column.id);
    lanes.push(
      lane ? { ...lane, ...columnFields(column) } : laneFromColumn(column),
    );
  }
  const config = { ...board.config, cardTypes: cardTypesOf(details) };
  return withSummary({ board: { ...board, lanes, config }, summary: details });
}

export interface MapLanesParams {
  readonly board: Board;
  readonly update: (lane: BoardLane) => BoardLane;
}

export function mapLanes({ board, update }: MapLanesParams): Board {
  return { ...board, lanes: board.lanes.map(update) };
}

export interface WithColumnParams {
  readonly board: Board;
  readonly column: ColumnData;
}

/** O quadro com a coluna como o serviço a devolveu; os cards e a leitura deles ficam. */
export function withColumn({ board, column }: WithColumnParams): Board {
  return mapLanes({
    board,
    update: (lane) =>
      lane.id === column.id ? { ...lane, ...columnFields(column) } : lane,
  });
}

/** O quadro com a coluna nova no fim, já lida, porque nasce sem cards. */
export function withAddedColumn({ board, column }: WithColumnParams): Board {
  const lane: BoardLane = {
    ...columnFields(column),
    cards: [],
    page: { kind: 'ready', hasMore: false },
  };
  return { ...board, lanes: [...board.lanes, lane] };
}

export interface WithoutColumnParams {
  readonly board: Board;
  readonly columnId: string;
}

export function withoutColumn({ board, columnId }: WithoutColumnParams): Board {
  return {
    ...board,
    lanes: board.lanes.filter((lane) => lane.id !== columnId),
  };
}

export interface WithColumnAtParams {
  readonly board: Board;
  readonly columnId: string;
  readonly index: number;
}

/** O quadro com a coluna na posição pedida. */
export function withColumnAt({
  board,
  columnId,
  index,
}: WithColumnAtParams): Board {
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
