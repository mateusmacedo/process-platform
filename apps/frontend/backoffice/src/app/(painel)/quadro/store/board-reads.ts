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
type LanePlacement = (params: LanePageParams) => Board;

interface PageRead {
  readonly columnId: string;
  readonly cursor?: string;
  readonly place?: LanePlacement;
}

/** Colunas lidas ao mesmo tempo na abertura do quadro. */
const COLUMN_READS_AT_ONCE = 4;

interface BatchesParams<T> {
  readonly items: readonly T[];
  readonly run: (item: T) => Promise<void>;
}

/** Roda os itens em lotes de `COLUMN_READS_AT_ONCE`; o lote seguinte só começa quando o anterior termina. */
async function inBatches<T>(params: BatchesParams<T>): Promise<void> {
  const { items, run } = params;
  if (items.length === 0) {
    return;
  }
  const batch = items.slice(0, COLUMN_READS_AT_ONCE);
  await Promise.all(batch.map(run));
  const rest = items.slice(COLUMN_READS_AT_ONCE);
  await inBatches({ items: rest, run });
}

interface NoteDetailsParams {
  readonly revisions: BoardScope['revisions'];
  readonly details: BoardDetails;
}

/** Anota as revisões do quadro, das colunas e dos tipos de card, para o `If-Match` das edições. */
function noteDetails({ revisions, details }: NoteDetailsParams): void {
  revisions.note({
    key: boardRevisionKey(details.id),
    revision: details.revision,
  });
  for (const column of details.columns) {
    revisions.note({
      key: columnRevisionKey(column.id),
      revision: column.revision,
    });
  }
  for (const type of details.cardTypes) {
    revisions.note({
      key: cardTypeRevisionKey(type.id),
      revision: type.revision,
    });
  }
}

interface ColumnPagesParams extends BoardReadsParams {
  /** O cursor da próxima página de cada coluna já lida; `null` quando não há mais. */
  readonly cursors: Map<string, string | null>;
}

/** A leitura dos cards de cada coluna, uma página por vez. */
interface ColumnPages {
  readonly readPage: (read: PageRead) => Promise<void>;
  /** Lê a primeira página das colunas que ainda não foram lidas. */
  readonly readUnreadColumns: () => Promise<void>;
  readonly showLoading: (columnId: string) => void;
}

function createColumnPages(params: ColumnPagesParams): ColumnPages {
  const { scope, holder, cursors } = params;
  const { api, workspaceId, boardId, revisions } = scope;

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
        withLanePage({
          board,
          columnId,
          cards: [],
          page: { kind: 'failed', message },
        }),
      );
      return;
    }
    const { items, nextCursor } = result.value;
    for (const card of items) {
      revisions.note({
        key: cardRevisionKey(card.id),
        revision: card.revision,
      });
    }
    cursors.set(columnId, nextCursor);
    holder.update((board) =>
      place({
        board,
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
    await inBatches({
      items: unread,
      run: (columnId) => readPage({ columnId }),
    });
  }

  function showLoading(columnId: string) {
    holder.update((board) =>
      withLanePage({ board, columnId, cards: [], page: LANE_LOADING }),
    );
  }

  return { readPage, readUnreadColumns, showLoading };
}

/**
 * As leituras do quadro pelas rotas do serviço `board`: o quadro com as colunas, e os cards de cada coluna em páginas,
 * lidos 4 colunas por vez. Cada leitura anota as revisões, para o `If-Match` das edições.
 */
export function createBoardReads(params: BoardReadsParams): BoardReads {
  const { scope, holder } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  const cursors = new Map<string, string | null>();
  const { readPage, readUnreadColumns, showLoading } = createColumnPages({
    scope,
    holder,
    cursors,
  });

  return {
    async readBoard() {
      const result = await api.board.viewBoard({ workspaceId, boardId });
      if (!result.ok) {
        return result.error;
      }
      noteDetails({ revisions, details: result.value });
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
      noteDetails({ revisions, details });
      holder.update((board) => withLayout({ board, details }));
      await readUnreadColumns();
      return details;
    },
    async readKnownCard(cardId) {
      const result = await api.cards.viewCard({ workspaceId, cardId });
      if (!result.ok) {
        return;
      }
      const card = result.value;
      revisions.note({
        key: cardRevisionKey(card.id),
        revision: card.revision,
      });
      holder.update((board) => withKnownCard({ board, card }));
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
      await inBatches({
        items: columnIds,
        run: (columnId) => readPage({ columnId, place: withRereadLane }),
      });
    },
  };
}
