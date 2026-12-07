import type { ApiError } from '@/shared/api/api-result';
import type { BoardDetails } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';

import type { Board } from '../model/board';
import type { BoardScope } from './intent-acceptance';
import {
  boardRevisionKey,
  cardRevisionKey,
  cardTypeRevisionKey,
  columnRevisionKey,
} from './revision-book';
import { boardFromService, LANE_LOADING, withLayout } from './service-board';
import {
  type LanePageParams,
  withKnownCard,
  withLanePage,
  withRereadLane,
} from './service-cards';

/** O quadro confirmado pelo serviço, que as leituras trocam ou mudam e a tela recebe. */
export interface BoardHolder {
  readonly current: () => Board | null;
  readonly replace: (board: Board) => void;
  /** Muda o quadro confirmado, quando já há um. */
  readonly update: (change: (board: Board) => Board) => void;
}

export interface BoardReadsParams {
  readonly scope: BoardScope;
  readonly holder: BoardHolder;
}

/** As leituras do quadro aberto: inteiro, só as colunas e os catálogos, um card, mais uma página de uma coluna e a primeira página de novo. */
export interface BoardReads {
  /** Lê o quadro e a primeira página de cada coluna; devolve a falha da leitura do quadro. */
  readonly readBoard: () => Promise<ApiError | null>;
  /** Relê as colunas e os catálogos, mantendo os cards lidos; `null` quando a leitura falha. */
  readonly readLayout: () => Promise<BoardDetails | null>;
  /** Relê o card, se ele está na tela. */
  readonly readKnownCard: (cardId: string) => Promise<void>;
  readonly loadMore: (columnId: string) => Promise<void>;
  /** Relê a primeira página das colunas, no lugar dos cards que elas mostravam. */
  readonly rereadColumns: (columnIds: readonly string[]) => Promise<void>;
}

/** Como a página lida entra na coluna: somada aos cards dela, ou no lugar deles. */
type LanePlacement = (board: Board, params: LanePageParams) => Board;

interface PageRead {
  readonly columnId: string;
  readonly cursor?: string;
  readonly place?: LanePlacement;
}

/** Colunas lidas ao mesmo tempo na abertura do quadro. */
const COLUMN_READS_AT_ONCE = 4;

async function inBatches<T>(
  items: readonly T[],
  run: (item: T) => Promise<void>,
): Promise<void> {
  for (let start = 0; start < items.length; start += COLUMN_READS_AT_ONCE) {
    const batch = items.slice(start, start + COLUMN_READS_AT_ONCE);
    await Promise.all(batch.map(run));
  }
}

/**
 * As leituras do quadro pelas rotas do serviço `board`: o quadro com as colunas, e os cards de cada coluna em páginas,
 * lidos 4 colunas por vez. Cada leitura anota as revisões, para o `If-Match` das edições.
 */
export function createBoardReads(params: BoardReadsParams): BoardReads {
  const { scope, holder } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  const cursors = new Map<string, string | null>();

  function noteDetails(details: BoardDetails) {
    revisions.note(boardRevisionKey(details.id), details.revision);
    for (const column of details.columns) {
      revisions.note(columnRevisionKey(column.id), column.revision);
    }
    for (const type of details.cardTypes) {
      revisions.note(cardTypeRevisionKey(type.id), type.revision);
    }
  }

  async function readPage(read: PageRead): Promise<void> {
    const { columnId, cursor, place = withLanePage } = read;
    const result = await api.cards.listCards({
      workspaceId,
      boardId,
      columnId,
      cursor,
    });
    if (!result.ok) {
      const message = boardErrorMessage(result.error);
      holder.update((board) =>
        withLanePage(board, {
          columnId,
          cards: [],
          page: { kind: 'failed', message },
        }),
      );
      return;
    }
    const { items, nextCursor } = result.value;
    for (const card of items) {
      revisions.note(cardRevisionKey(card.id), card.revision);
    }
    cursors.set(columnId, nextCursor);
    holder.update((board) =>
      place(board, {
        columnId,
        cards: items,
        page: { kind: 'ready', hasMore: nextCursor !== null },
      }),
    );
  }

  async function readUnreadColumns(): Promise<void> {
    const unread: string[] = [];
    for (const lane of holder.current()?.lanes ?? []) {
      if (!cursors.has(lane.id) && lane.page?.kind === 'loading') {
        unread.push(lane.id);
      }
    }
    await inBatches(unread, (columnId) => readPage({ columnId }));
  }

  function showLoading(columnId: string) {
    holder.update((board) =>
      withLanePage(board, { columnId, cards: [], page: LANE_LOADING }),
    );
  }

  return {
    async readBoard() {
      const result = await api.board.viewBoard({ workspaceId, boardId });
      if (!result.ok) {
        return result.error;
      }
      noteDetails(result.value);
      cursors.clear();
      holder.replace(boardFromService(result.value));
      await readUnreadColumns();
      return null;
    },
    async readLayout() {
      const result = await api.board.viewBoard({ workspaceId, boardId });
      if (!result.ok) {
        return null;
      }
      const details = result.value;
      noteDetails(details);
      holder.update((board) => withLayout(board, details));
      await readUnreadColumns();
      return details;
    },
    async readKnownCard(cardId) {
      const result = await api.cards.viewCard({ workspaceId, cardId });
      if (!result.ok) {
        return;
      }
      const card = result.value;
      revisions.note(cardRevisionKey(card.id), card.revision);
      holder.update((board) => withKnownCard(board, card));
    },
    async loadMore(columnId) {
      const lane = holder.current()?.lanes.find((item) => item.id === columnId);
      if (!lane) {
        return;
      }
      if (lane.page?.kind === 'failed') {
        cursors.delete(columnId);
        showLoading(columnId);
        await readPage({ columnId });
        return;
      }
      const cursor = cursors.get(columnId);
      if (!cursor) {
        return;
      }
      showLoading(columnId);
      await readPage({ columnId, cursor });
    },
    async rereadColumns(columnIds) {
      await inBatches(columnIds, (columnId) =>
        readPage({ columnId, place: withRereadLane }),
      );
    },
  };
}
