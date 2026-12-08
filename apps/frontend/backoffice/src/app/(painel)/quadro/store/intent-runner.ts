import type { ApiErrorKind } from '@/shared/api/api-result';
import { boardErrorMessage } from '@/shared/api/board-errors';

import type { IntentOutcome } from './board-intents';
import type { BoardReads } from './board-reads';
import type { ConfirmedBoard } from './confirmed-board';
import type { BoardScope, FollowUp } from './intent-acceptance';
import type { IntentQueue, QueuedIntent } from './intent-queue';
import { refusalOf } from './intent-refusal';
import { sendIntent } from './intent-requests';

/** Falhas que uma nova tentativa da mesma intenção pode resolver; as outras são a recusa do serviço. */
const PASSING_FAILURES: ReadonlySet<ApiErrorKind> = new Set([
  'network',
  'timeout',
  'server',
]);

interface RereadCardsParams {
  readonly reads: BoardReads;
  readonly cardIds: readonly string[];
}

/** Relê os cards um de cada vez, na ordem dada: a releitura seguinte só começa quando a anterior termina. */
async function rereadCardsInOrder({
  reads,
  cardIds,
}: RereadCardsParams): Promise<void> {
  const [first, ...rest] = cardIds;
  if (first === undefined) {
    return;
  }
  await reads.readKnownCard(first);
  await rereadCardsInOrder({ reads, cardIds: rest });
}

interface FollowUpParams {
  readonly reads: BoardReads;
  readonly next: FollowUp;
}

/** Relê o que a resposta mudou sem trazer: o quadro inteiro, as colunas ou os cards. */
async function followUp({ reads, next }: FollowUpParams): Promise<void> {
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
  await rereadCardsInOrder({ reads, cardIds: [...cardIds] });
}

export interface IntentRunnerParams {
  readonly scope: BoardScope;
  readonly queue: IntentQueue;
  readonly board: ConfirmedBoard;
  readonly reads: BoardReads;
}

/** Envia as intenções da fila, uma por vez e na ordem pedida, e aplica cada resposta ao quadro confirmado. */
export interface IntentRunner {
  /** Envia o que está na fila; não faz nada enquanto envia ou quando a fila parou numa falha passageira. */
  readonly drain: () => Promise<void>;
  readonly sending: () => boolean;
  /** Espera o envio em andamento terminar. */
  readonly flush: () => Promise<void>;
}

export function createIntentRunner(params: IntentRunnerParams): IntentRunner {
  const { scope, queue, board, reads } = params;
  let sending = false;
  let flushWaiters: (() => void)[] = [];

  async function perform(entry: QueuedIntent): Promise<IntentOutcome | null> {
    const { intent, idempotencyKey } = entry;
    queue.markSent(entry);
    const result = await sendIntent({ scope, intent, idempotencyKey });
    queue.setRetrying(false);
    if (result.ok) {
      queue.stallWith(null);
      const accepted = result.value;
      const before = board.current();
      board.update(accepted.apply);
      if (before !== null && accepted.followUp) {
        await followUp({ reads, next: accepted.followUp(before) });
      }
      return { kind: 'done', createdId: accepted.createdId };
    }
    if (PASSING_FAILURES.has(result.error.kind)) {
      queue.stallWith(boardErrorMessage(result.error));
      return null;
    }
    queue.stallWith(null);
    return refusalOf({
      intent,
      error: result.error,
      board: board.current(),
      reads,
    });
  }

  function releaseFlushWaiters() {
    const waiters = flushWaiters;
    flushWaiters = [];
    for (const release of waiters) {
      release();
    }
  }

  async function drain(): Promise<void> {
    if (sending || (queue.stalled() && !queue.retrying())) {
      return;
    }
    sending = true;
    board.publish();
    let entry = queue.first();
    while (entry !== undefined) {
      const outcome = await perform(entry);
      if (outcome === null) {
        break;
      }
      queue.settleFirst(outcome);
      board.publish();
      entry = queue.first();
    }
    sending = false;
    board.publish();
    releaseFlushWaiters();
  }

  return {
    drain,
    sending: () => sending,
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
