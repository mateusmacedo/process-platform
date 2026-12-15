import { PANEL_API_ROUTE } from './panel-api';
import type {
  RealtimeChange,
  RealtimeChannel,
  RealtimeListener,
  RealtimeOpenParams,
  RealtimeResourceType,
  RealtimeScope,
  RealtimeSubscription,
} from './realtime-channel';

const STREAM_PATH = '/v1/realtime/stream';
const EVENT_SOURCE_CLOSED = 2;
const RESOURCE_TYPES: readonly string[] = [
  'board',
  'column',
  'card',
  'run',
  'task',
];

/** O que o adaptador usa do `EventSource` do navegador; o teste entrega um falso. */
export interface EventSourceLike {
  readonly readyState: number;
  readonly addEventListener: (
    type: string,
    listener: (event: { readonly data?: unknown }) => void,
  ) => void;
  readonly close: () => void;
}

export interface EventSourceChannelOptions {
  /** Abre a conexão; sem ele, o `EventSource` do navegador. */
  readonly connect?: (url: string) => EventSourceLike;
  /** Sem ele, `PANEL_API_ROUTE`. */
  readonly baseUrl?: string;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function scopeOf(value: unknown): RealtimeScope {
  if (!isRecord(value)) {
    return {};
  }
  const scope: Record<string, string> = {};
  for (const key of ['boardId', 'cardId', 'runId', 'taskId']) {
    const field = value[key];
    if (typeof field === 'string') {
      scope[key] = field;
    }
  }
  return scope;
}

function changeOf(data: unknown): RealtimeChange | null {
  if (typeof data !== 'string') {
    return null;
  }
  let body: unknown;
  try {
    body = JSON.parse(data);
  } catch {
    return null;
  }
  if (!isRecord(body) || !isRecord(body.resource)) {
    return null;
  }
  const { type, id, revision } = body.resource;
  if (
    typeof type !== 'string' ||
    !RESOURCE_TYPES.includes(type) ||
    typeof id !== 'string' ||
    typeof revision !== 'number'
  ) {
    return null;
  }
  return {
    resource: { type: type as RealtimeResourceType, id, revision },
    scope: scopeOf(body.scope),
  };
}

export function realtimeStreamUrl(
  params: Pick<RealtimeOpenParams, 'workspaceId' | 'resources'> & {
    readonly baseUrl?: string;
  },
): string {
  const query = new URLSearchParams({ workspaceId: params.workspaceId });
  for (const resource of params.resources) {
    query.append('resource', resource);
  }
  return `${params.baseUrl ?? PANEL_API_ROUTE}${STREAM_PATH}?${query.toString()}`;
}

function connectWithBrowser(url: string): EventSourceLike {
  return new EventSource(url);
}

function listen(source: EventSourceLike, listener: RealtimeListener) {
  let dropped = false;
  source.addEventListener('ready', () => {
    const afterDrop = dropped;
    dropped = false;
    listener.status('open');
    listener.ready({ afterDrop });
  });
  source.addEventListener('change', (event) => {
    const change = changeOf(event.data);
    if (change !== null) {
      listener.change(change);
    }
  });
  source.addEventListener('reset', () => listener.reset());
  source.addEventListener('error', () => {
    if (source.readyState === EVENT_SOURCE_CLOSED) {
      listener.status('closed');
      return;
    }
    dropped = true;
    listener.status('reconnecting');
  });
}

const IDLE_SUBSCRIPTION: RealtimeSubscription = { close: () => undefined };

/**
 * Adaptador da porta de tempo real sobre o `EventSource`: abre `GET /panel-api/v1/realtime/stream` na própria origem
 * (o cookie vai sozinho) e traduz os eventos `ready`, `change` e `reset` e a queda da conexão. O próprio
 * `EventSource` reconecta e devolve o `Last-Event-ID`.
 *
 * NOTE: sem `EventSource` no ambiente (os testes de interface em jsdom), o canal não abre nada.
 */
export function createEventSourceChannel(
  options: EventSourceChannelOptions = {},
): RealtimeChannel {
  const { baseUrl } = options;
  const connect =
    options.connect ??
    (typeof EventSource === 'undefined' ? null : connectWithBrowser);
  return {
    open(params) {
      if (connect === null) {
        return IDLE_SUBSCRIPTION;
      }
      params.listener.status('connecting');
      const source = connect(realtimeStreamUrl({ ...params, baseUrl }));
      listen(source, params.listener);
      return { close: () => source.close() };
    },
  };
}
