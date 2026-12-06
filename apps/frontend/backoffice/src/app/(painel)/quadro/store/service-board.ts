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

/**
 * O quadro com o que o serviço devolveu dele: prefixo, coluna de conclusão, regras, etiquetas e, do campo de
 * transição, os inícios automáticos e os roteiros de processo.
 */
export function withSummary(board: Board, summary: BoardSummary): Board {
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

export function mapLanes(
  board: Board,
  update: (lane: BoardLane) => BoardLane,
): Board {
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
