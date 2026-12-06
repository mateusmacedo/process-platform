import type { ApiErrorKind } from '@/shared/api/api-result';
import { boardErrorMessage } from '@/shared/api/board-errors';

import type { Board } from '../model/board';
import type { BoardIntent, IntentOutcome } from './board-intents';
import { createBoardReadings } from './board-readings';
import { createBoardReads } from './board-reads';
import {
  type BoardCommandSnapshot,
  type BoardCommandStore,
  SAVED,
  type SaveStatus,
} from './board-store';
import type { BoardServiceApi, FollowUp } from './intent-acceptance';
import { previewIntent } from './intent-preview';
import { refusalOf } from './intent-refusal';
import { sendIntent } from './intent-requests';
import { createRevisionBook, type RevisionBook } from './revision-book';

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

/** Falhas que uma nova tentativa da mesma intenção pode resolver; as outras são a recusa do serviço. */
const PASSING_FAILURES: ReadonlySet<ApiErrorKind> = new Set([
  'network',
  'timeout',
  'server',
]);

function randomKey(): string {
  return crypto.randomUUID();
}

/**
 * Adaptador por comandos da porta do quadro, sobre as rotas do serviço `board`: lê o quadro e os cards de cada coluna
 * em páginas, envia cada intenção como um comando, um de cada vez e na ordem pedida, e mostra na hora o efeito
 * provável da intenção, desfeito se o serviço recusar. Depois da resposta, relê o que ela mudou sem trazer (o pai cuja
 * contagem de filhos mudou, as colunas depois do arquivamento, o quadro depois da restauração). A falha passageira
 * para a fila até a nova tentativa, com a mesma chave.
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

  const reads = createBoardReads({
    scope,
    holder: {
      current: () => confirmed,
      replace: (board) => {
        confirmed = board;
        publish();
      },
      update: confirm,
    },
  });

  async function followUp(next: FollowUp): Promise<void> {
    if (next.board) {
      await reads.readBoard();
      return;
    }
    if (next.layout) {
      await reads.readLayout();
    }
    const cardIds = new Set<string>();
    for (const cardId of next.cards ?? []) {
      if (cardId !== undefined) {
        cardIds.add(cardId);
      }
    }
    for (const cardId of cardIds) {
      await reads.readKnownCard(cardId);
    }
  }

  async function perform(entry: QueuedIntent): Promise<IntentOutcome | null> {
    const { intent, idempotencyKey } = entry;
    const result = await sendIntent({ scope, intent, idempotencyKey });
    retrying = false;
    if (result.ok) {
      stall = null;
      const accepted = result.value;
      const before = confirmed;
      confirm(accepted.apply);
      if (before !== null && accepted.followUp) {
        await followUp(accepted.followUp(before));
      }
      return { kind: 'done', createdId: accepted.createdId };
    }
    if (PASSING_FAILURES.has(result.error.kind)) {
      stall = boardErrorMessage(result.error);
      return null;
    }
    stall = null;
    return refusalOf({ intent, error: result.error, board: confirmed, reads });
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
      const failure = await reads.readBoard();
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
    loadMore: reads.loadMore,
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
      const failure = await reads.readBoard();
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
    readings: createBoardReadings({ scope, board: () => snapshot.board }),
  };
}
