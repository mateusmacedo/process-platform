import type {
  RealtimeChange,
  RealtimeChannel,
  RealtimeListener,
  RealtimeOpenParams,
} from './realtime-channel';
import type { EventSourceLike } from './realtime-event-source';

/** O `EventSource` falso: o teste dispara os eventos e a queda, e confere o fechamento. */
export class FakeEventSource implements EventSourceLike {
  readyState = 1;
  readonly close = vi.fn(() => {
    this.readyState = 2;
  });
  private readonly handlers = new Map<
    string,
    ((event: { readonly data?: unknown }) => void)[]
  >();

  constructor(readonly url: string) {}

  addEventListener(
    type: string,
    listener: (event: { readonly data?: unknown }) => void,
  ) {
    this.handlers.set(type, [...(this.handlers.get(type) ?? []), listener]);
  }

  emit(type: string, data?: unknown) {
    for (const handler of this.handlers.get(type) ?? []) {
      handler({ data });
    }
  }

  drop() {
    this.readyState = 0;
    this.emit('error');
  }

  closeForGood() {
    this.readyState = 2;
    this.emit('error');
  }
}

export interface FakeChannel extends RealtimeChannel {
  readonly opened: RealtimeOpenParams[];
  readonly closed: number[];
  readonly listener: () => RealtimeListener;
}

/** A porta falsa: guarda cada abertura e devolve o ouvinte da última, para o teste disparar o que o servidor mandaria. */
export function createFakeChannel(): FakeChannel {
  const opened: RealtimeOpenParams[] = [];
  const closed: number[] = [];
  return {
    opened,
    closed,
    listener: () => {
      const last = opened.at(-1);
      if (last === undefined) {
        throw new Error('Nenhuma conexão aberta.');
      }
      return last.listener;
    },
    open(params) {
      opened.push(params);
      const index = opened.length - 1;
      return { close: () => closed.push(index) };
    },
  };
}

export function changeOf(
  type: RealtimeChange['resource']['type'],
  id: string,
  revision: number,
): RealtimeChange {
  return { resource: { type, id, revision }, scope: {} };
}
