import { boardErrorMessage } from '@/shared/api/board-errors';

import { createBoardReadings } from './board-readings';
import { createBoardReads } from './board-reads';
import type { BoardCommandStore } from './board-store';
import { createConfirmedBoard } from './confirmed-board';
import type { BoardServiceApi } from './intent-acceptance';
import { createIntentQueue } from './intent-queue';
import { createIntentRunner } from './intent-runner';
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

function randomKey(): string {
  return crypto.randomUUID();
}

/**
 * Adaptador por comandos da porta do quadro, sobre as rotas do serviço `board`: lê o quadro e os cards por coluna, em
 * páginas, e envia cada intenção como um comando, um por vez, na ordem pedida, com o efeito provável na hora. Depois
 * da resposta, relê o que ela mudou sem trazer. A falha passageira para a fila até a nova tentativa, com a mesma
 * chave; edições seguidas do mesmo card que ainda esperam a vez, como a digitação do título, viram um comando só.
 */
export function createCommandBoardStore(
  params: CommandBoardStoreParams,
): BoardCommandStore {
  const { api, workspaceId, boardId } = params;
  const revisions = params.revisions ?? createRevisionBook();
  const newKey = params.newKey ?? randomKey;
  const scope = { api, workspaceId, boardId, revisions };
  const queue = createIntentQueue();
  const board = createConfirmedBoard(queue);
  const reads = createBoardReads({ scope, holder: board });
  const runner = createIntentRunner({ scope, queue, board, reads });

  return {
    async load() {
      const failure = await reads.readBoard();
      if (failure !== null) {
        return { kind: 'failed', message: boardErrorMessage(failure) };
      }
      const confirmed = board.current();
      return confirmed === null
        ? { kind: 'empty' }
        : { kind: 'found', board: board.snapshot().board ?? confirmed };
    },
    snapshot: board.snapshot,
    subscribe: board.subscribe,
    send(intent) {
      return new Promise((settle) => {
        queue.add({ intent, idempotencyKey: newKey(), settle });
        board.publish();
        void runner.drain();
      });
    },
    loadMore: reads.loadMore,
    rereadCard: reads.readKnownCard,
    revisionOf: revisions.of,
    retry() {
      if (!queue.stalled() || queue.retrying()) {
        return;
      }
      queue.setRetrying(true);
      void runner.drain();
    },
    async refresh() {
      if (runner.sending() || queue.entries().length > 0) {
        return null;
      }
      const details = await reads.readLayout();
      if (details === null) {
        return null;
      }
      await reads.rereadColumns(details.columns.map((column) => column.id));
      return board.snapshot().board;
    },
    flush: runner.flush,
    async discardUnsent() {
      queue.discardWaiting(runner.sending());
      board.publish();
      await runner.flush();
      queue.discardWaiting(false);
      board.publish();
    },
    readings: createBoardReadings({
      scope,
      board: () => board.snapshot().board,
    }),
  };
}
