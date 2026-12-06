import type { ApiError, ApiErrorKind } from '@/shared/api/api-result';
import type { BoardDetails } from '@/shared/api/board-contract';
import {
  boardErrorCode,
  boardErrorMessage,
  wipLimitMessage,
} from '@/shared/api/board-errors';

import { type Board, findCard } from '../model/board';
import type { BoardIntent, IntentOutcome } from './board-intents';
import {
  type BoardCommandSnapshot,
  type BoardCommandStore,
  SAVED,
  type SaveStatus,
} from './board-store';
import { previewIntent } from './intent-preview';
import { type BoardServiceApi, sendIntent } from './intent-requests';
import {
  boardRevisionKey,
  cardRevisionKey,
  columnRevisionKey,
  createRevisionBook,
  type RevisionBook,
} from './revision-book';
import {
  boardFromService,
  LANE_LOADING,
  withCard,
  withLanePage,
  withLayout,
} from './service-board';

export interface CommandBoardStoreParams {
  readonly api: BoardServiceApi;
  readonly workspaceId: string;
  readonly boardId: string;
  /** O caderno de revisões dividido com a lista de quadros; sem ele, o quadro tem um só dele. */
  readonly revisions?: RevisionBook;
  /** Gera a chave de cada intenção; sem ele, `crypto.randomUUID`. */
  readonly newKey?: () => string;
}

interface QueuedIntent {
  readonly intent: BoardIntent;
  readonly idempotencyKey: string;
  readonly settle: (outcome: IntentOutcome) => void;
}

/** Colunas lidas ao mesmo tempo na abertura do quadro. */
const COLUMN_READS_AT_ONCE = 4;

/** Falhas que uma nova tentativa da mesma intenção pode resolver; as outras são a recusa do serviço. */
const PASSING_FAILURES: ReadonlySet<ApiErrorKind> = new Set([
  'network',
  'timeout',
  'server',
]);

function randomKey(): string {
  return crypto.randomUUID();
}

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
 * Adaptador por comandos da porta do quadro, sobre as rotas do serviço `board`: lê o quadro e os cards de cada coluna
 * em páginas, envia cada intenção como um comando, um de cada vez e na ordem pedida, e mostra na hora o efeito
 * provável da intenção, desfeito se o serviço recusar. A falha passageira para a fila até a nova tentativa, com a
 * mesma chave. No `412`, relê o card ou as colunas (sem perder os cards já lidos); no limite da coluna, relê as
 * colunas para dizer a ocupação.
 */
export function createCommandBoardStore(
  params: CommandBoardStoreParams,
): BoardCommandStore {
  const { api, workspaceId, boardId } = params;
  const revisions = params.revisions ?? createRevisionBook();
  const newKey = params.newKey ?? randomKey;
  const scope = { api, workspaceId, boardId, revisions };
  const listeners = new Set<() => void>();
  const queue: QueuedIntent[] = [];
  const cursors = new Map<string, string | null>();
  let flushWaiters: (() => void)[] = [];
  let confirmed: Board | null = null;
  let sending = false;
  let stall: string | null = null;
  let retrying = false;
  let snapshot: BoardCommandSnapshot = { board: null, status: SAVED };

  function statusNow(): SaveStatus {
    if (stall !== null) {
      return { kind: 'failed', message: stall, busy: retrying };
    }
    return queue.length > 0 ? { kind: 'pending' } : SAVED;
  }

  function publish() {
    let board = confirmed;
    if (board !== null) {
      for (const entry of queue) {
        board = previewIntent(board, entry.intent);
      }
    }
    snapshot = { board, status: statusNow() };
    for (const listener of listeners) {
      listener();
    }
  }

  function confirm(update: (board: Board) => Board) {
    if (confirmed !== null) {
      confirmed = update(confirmed);
    }
    publish();
  }

  function noteDetails(details: BoardDetails) {
    revisions.note(boardRevisionKey(details.id), details.revision);
    for (const column of details.columns) {
      revisions.note(columnRevisionKey(column.id), column.revision);
    }
  }

  async function readPage(columnId: string, cursor?: string): Promise<void> {
    const result = await api.cards.listCards({
      workspaceId,
      boardId,
      columnId,
      cursor,
    });
    if (!result.ok) {
      const message = boardErrorMessage(result.error);
      confirm((board) =>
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
    confirm((board) =>
      withLanePage(board, {
        columnId,
        cards: items,
        page: { kind: 'ready', hasMore: nextCursor !== null },
      }),
    );
  }

  async function readUnreadColumns(): Promise<void> {
    const unread: string[] = [];
    for (const lane of confirmed?.lanes ?? []) {
      if (!cursors.has(lane.id) && lane.page?.kind === 'loading') {
        unread.push(lane.id);
      }
    }
    await inBatches(unread, (columnId) => readPage(columnId));
  }

  async function readBoard(): Promise<ApiError | null> {
    const result = await api.board.viewBoard({ workspaceId, boardId });
    if (!result.ok) {
      return result.error;
    }
    noteDetails(result.value);
    cursors.clear();
    confirmed = boardFromService(result.value);
    publish();
    await readUnreadColumns();
    return null;
  }

  async function readLayout(): Promise<BoardDetails | null> {
    const result = await api.board.viewBoard({ workspaceId, boardId });
    if (!result.ok) {
      return null;
    }
    noteDetails(result.value);
    const details = result.value;
    confirm((board) => withLayout(board, details));
    await readUnreadColumns();
    return details;
  }

  async function readCard(cardId: string): Promise<void> {
    const result = await api.cards.viewCard({ workspaceId, cardId });
    if (!result.ok) {
      return;
    }
    const card = result.value;
    revisions.note(cardRevisionKey(card.id), card.revision);
    confirm((board) => withCard(board, card, { kind: 'keep' }));
  }

  async function wipRefusal(
    intent: Extract<BoardIntent, { kind: 'move-card' }>,
    error: ApiError,
  ): Promise<string> {
    const lanes = confirmed?.lanes ?? [];
    const origin = findCard({ lanes, cardId: intent.cardId })?.lane;
    const known = lanes.find((lane) => lane.id === intent.columnId);
    const details = await readLayout();
    const column = details?.columns.find((item) => item.id === intent.columnId);
    const limit = column?.wip?.limit ?? known?.wipLimit;
    const columnName = column?.name ?? known?.title;
    if (!origin || limit === undefined || columnName === undefined) {
      return boardErrorMessage(error);
    }
    const occupancy = column?.cardCount ?? known?.cardCount ?? limit;
    return wipLimitMessage({
      columnName,
      occupancy,
      limit,
      currentColumnName: origin.title,
    });
  }

  async function refusalOf(
    intent: BoardIntent,
    error: ApiError,
  ): Promise<string> {
    const code = boardErrorCode(error);
    if (code === 'column_wip_limit' && intent.kind === 'move-card') {
      return wipRefusal(intent, error);
    }
    if (code === 'precondition_failed') {
      if (intent.kind === 'edit-card') {
        await readCard(intent.cardId);
      } else {
        await readLayout();
      }
    }
    return boardErrorMessage(error);
  }

  async function perform(entry: QueuedIntent): Promise<IntentOutcome | null> {
    const { intent, idempotencyKey } = entry;
    const result = await sendIntent({ scope, intent, idempotencyKey });
    retrying = false;
    if (result.ok) {
      stall = null;
      const accepted = result.value;
      confirm(accepted.apply);
      return { kind: 'done', createdId: accepted.createdId };
    }
    if (PASSING_FAILURES.has(result.error.kind)) {
      stall = boardErrorMessage(result.error);
      return null;
    }
    stall = null;
    return { kind: 'refused', message: await refusalOf(intent, result.error) };
  }

  function releaseFlushWaiters() {
    const waiters = flushWaiters;
    flushWaiters = [];
    for (const release of waiters) {
      release();
    }
  }

  async function drain(): Promise<void> {
    if (sending || (stall !== null && !retrying)) {
      return;
    }
    sending = true;
    publish();
    while (queue.length > 0) {
      const entry = queue[0];
      const outcome = await perform(entry);
      if (outcome === null) {
        break;
      }
      queue.shift();
      entry.settle(outcome);
      publish();
    }
    sending = false;
    publish();
    releaseFlushWaiters();
  }

  return {
    async load() {
      const failure = await readBoard();
      if (failure !== null) {
        return { kind: 'failed', message: boardErrorMessage(failure) };
      }
      return confirmed === null
        ? { kind: 'empty' }
        : { kind: 'found', board: snapshot.board ?? confirmed };
    },
    snapshot: () => snapshot,
    subscribe(listener) {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
    send(intent) {
      return new Promise((settle) => {
        queue.push({ intent, idempotencyKey: newKey(), settle });
        publish();
        void drain();
      });
    },
    async loadMore(columnId) {
      const lane = confirmed?.lanes.find((item) => item.id === columnId);
      if (!lane) {
        return;
      }
      if (lane.page?.kind === 'failed') {
        cursors.delete(columnId);
        confirm((board) =>
          withLanePage(board, { columnId, cards: [], page: LANE_LOADING }),
        );
        await readPage(columnId);
        return;
      }
      const cursor = cursors.get(columnId);
      if (!cursor) {
        return;
      }
      confirm((board) =>
        withLanePage(board, { columnId, cards: [], page: LANE_LOADING }),
      );
      await readPage(columnId, cursor);
    },
    retry() {
      if (stall === null || retrying) {
        return;
      }
      retrying = true;
      void drain();
    },
    async refresh() {
      if (sending || queue.length > 0) {
        return null;
      }
      const failure = await readBoard();
      return failure === null ? snapshot.board : null;
    },
    flush() {
      if (!sending) {
        return Promise.resolve();
      }
      return new Promise((release) => {
        flushWaiters.push(release);
      });
    },
  };
}
