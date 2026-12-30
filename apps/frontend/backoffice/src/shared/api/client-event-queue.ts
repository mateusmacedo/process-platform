/** O lote do começo da fila e o que sobra. */
export interface Batch<T> {
  readonly items: readonly T[];
  readonly rest: readonly T[];
}

export interface EventQueueParams<T> {
  /** Quantos eventos a aba aceita ao todo. */
  readonly capacity: number;
  readonly batchOf: (pending: readonly T[]) => Batch<T>;
  /** Rejeita quando o relato não saiu; a fila o guarda e tenta de novo. */
  readonly send: (items: readonly T[]) => Promise<void>;
}

export interface EventQueue<T> {
  readonly hasRoom: () => boolean;
  readonly add: (item: T) => void;
  /** Tira da fila o que não deve mais sair. */
  readonly discard: (unwanted: (item: T) => boolean) => void;
  /** Envia o próximo lote já. */
  readonly flush: () => void;
  /** Envia todos os lotes já, porque a página está fechando. */
  readonly flushAll: () => void;
  readonly stop: () => void;
}

export const SEND_DELAY_MS = 1_000;
export const RETRY_DELAY_MS = 30_000;
const MAX_SEND_ATTEMPTS = 5;

/**
 * Uma fila de relato, com a cota e as novas tentativas dela.
 *
 * WHY: o pedido falha justamente quando a rede ou o BFF caiu, e o relato dele falha junto; o que não saiu volta para a
 * fila e tenta de novo mais tarde, um número limitado de vezes. Qualquer resposta do BFF, mesmo a recusa, encerra o
 * assunto.
 */
export function createEventQueue<T>(
  params: EventQueueParams<T>,
): EventQueue<T> {
  let pending: readonly T[] = [];
  let accepted = 0;
  let failedAttempts = 0;
  let timer: ReturnType<typeof setTimeout> | undefined;
  let stopped = false;

  function schedule(delayMs: number): void {
    if (timer === undefined && !stopped) {
      timer = setTimeout(flush, delayMs);
    }
  }

  function giveBack(items: readonly T[]): void {
    failedAttempts += 1;
    if (failedAttempts < MAX_SEND_ATTEMPTS) {
      pending = [...items, ...pending];
      schedule(RETRY_DELAY_MS);
    }
  }

  async function send(items: readonly T[]): Promise<void> {
    try {
      await params.send(items);
      failedAttempts = 0;
    } catch {
      giveBack(items);
    }
  }

  function flush(): void {
    clearTimeout(timer);
    timer = undefined;
    const { items, rest } = params.batchOf(pending);
    pending = rest;
    if (items.length > 0) {
      void send(items);
    }
    if (pending.length > 0) {
      schedule(SEND_DELAY_MS);
    }
  }

  function hasRoom(): boolean {
    return !stopped && accepted < params.capacity;
  }

  return {
    hasRoom,
    add: (item) => {
      if (!hasRoom()) {
        return;
      }
      accepted += 1;
      pending = [...pending, item];
      schedule(SEND_DELAY_MS);
    },
    discard: (unwanted) => {
      pending = pending.filter((item) => !unwanted(item));
    },
    flush,
    flushAll: () => {
      do {
        flush();
      } while (pending.length > 0);
    },
    stop: () => {
      flush();
      stopped = true;
      clearTimeout(timer);
    },
  };
}
