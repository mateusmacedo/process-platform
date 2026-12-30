import type { BoardIntent, IntentOutcome } from './board-intents';
import { SAVED, type SaveStatus } from './board-store';
import { mergeIntents } from './intent-merge';

export interface QueuedIntent {
  readonly intent: BoardIntent;
  readonly idempotencyKey: string;
  readonly settle: (outcome: IntentOutcome) => void;
}

/** As intenções já enviadas, que a nova tentativa repete com o mesmo corpo e a mesma chave. */
type SentIntents = WeakSet<QueuedIntent>;

interface JoinLastParams {
  readonly queue: QueuedIntent[];
  readonly sent: SentIntents;
  readonly entry: QueuedIntent;
}

/**
 * Junta a intenção à última da fila quando as duas são edições seguidas do mesmo card e a última ainda não foi
 * enviada; as duas esperas terminam com o mesmo desfecho. `false` quando não dá para juntar.
 */
function joinLast(params: JoinLastParams): boolean {
  const { queue, sent, entry } = params;
  const index = queue.length - 1;
  const last = queue[index];
  if (last === undefined || sent.has(last)) {
    return false;
  }
  const intent = mergeIntents({ earlier: last.intent, later: entry.intent });
  if (intent === null) {
    return false;
  }
  queue[index] = {
    intent,
    idempotencyKey: last.idempotencyKey,
    settle: (outcome) => {
      last.settle(outcome);
      entry.settle(outcome);
    },
  };
  return true;
}

/** A fila das intenções que esperam a vez ou a resposta do serviço, e a situação do salvamento delas. */
export interface IntentQueue {
  readonly entries: () => readonly QueuedIntent[];
  readonly status: () => SaveStatus;
  /** Põe a intenção no fim, ou a junta à última quando as duas são edições seguidas do mesmo card. */
  readonly add: (entry: QueuedIntent) => void;
  readonly first: () => QueuedIntent | undefined;
  /** Tira a primeira intenção da fila e encerra a espera dela com o desfecho. */
  readonly settleFirst: (outcome: IntentOutcome) => void;
  readonly markSent: (entry: QueuedIntent) => void;
  /**
   * Tira da fila o que não está sendo enviado. A espera dos retirados não termina: quem pediu está saindo da tela, e um
   * desfecho dispararia aviso ou continuação do que a pessoa mandou descartar.
   */
  readonly discardWaiting: (inFlight: boolean) => void;
  /** A falha passageira que parou a fila; `null` a libera. */
  readonly stallWith: (message: string | null) => void;
  readonly stalled: () => boolean;
  readonly retrying: () => boolean;
  readonly setRetrying: (retrying: boolean) => void;
}

export function createIntentQueue(): IntentQueue {
  const queue: QueuedIntent[] = [];
  const sent: SentIntents = new WeakSet();
  let stall: string | null = null;
  let retrying = false;

  return {
    entries: () => queue,
    status() {
      if (stall !== null) {
        return { kind: 'failed', message: stall, busy: retrying };
      }
      return queue.length > 0 ? { kind: 'pending' } : SAVED;
    },
    add(entry) {
      if (!joinLast({ queue, sent, entry })) {
        queue.push(entry);
      }
    },
    first: () => queue[0],
    settleFirst(outcome) {
      const entry = queue.shift();
      entry?.settle(outcome);
    },
    markSent: (entry) => {
      sent.add(entry);
    },
    discardWaiting(inFlight) {
      queue.splice(inFlight ? 1 : 0);
      if (!inFlight) {
        stall = null;
        retrying = false;
      }
    },
    stallWith: (message) => {
      stall = message;
    },
    stalled: () => stall !== null,
    retrying: () => retrying,
    setRetrying: (next) => {
      retrying = next;
    },
  };
}
