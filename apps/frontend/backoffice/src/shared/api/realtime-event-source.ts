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
const REOPEN_FIRST_DELAY_MS = 2_000;
const REOPEN_MAX_DELAY_MS = 30_000;
const RESOURCE_TYPES: ReadonlySet<string> = new Set([
  'board',
  'column',
  'card',
  'run',
  'task',
  'suggestion',
]);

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
  /** Sorteia, de 0 a 1, a parte variável da espera antes de reabrir; sem ele, `Math.random`. */
  readonly random?: () => number;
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
    !RESOURCE_TYPES.has(type) ||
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

interface ListenParams {
  readonly source: EventSourceLike;
  readonly listener: RealtimeListener;
  /** A conexão reabre uma que fechou de vez: o primeiro `ready` dela já conta como volta depois da queda. */
  readonly reopening: boolean;
  readonly opened: () => void;
  readonly closedForGood: () => void;
}

function listen(params: ListenParams) {
  const { source, listener } = params;
  let dropped = params.reopening;
  source.addEventListener('ready', () => {
    const afterDrop = dropped;
    dropped = false;
    params.opened();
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
      params.closedForGood();
      return;
    }
    dropped = true;
    listener.status('reconnecting');
  });
}

interface SpreadDelayParams {
  readonly delayMs: number;
  readonly random: () => number;
}

/**
 * WHY: a espera fica entre a metade e o total do degrau, para as abas que perderam o canal juntas (a troca da tarefa
 * do canal atrás da borda) não reabrirem todas no mesmo instante.
 */
function spreadDelay({ delayMs, random }: SpreadDelayParams): number {
  const half = delayMs / 2;
  return half + half * random();
}

function nextReopenDelay(delayMs: number): number {
  return Math.min(delayMs * 2, REOPEN_MAX_DELAY_MS);
}

interface ReopeningParams {
  readonly connect: () => EventSourceLike;
  readonly listener: RealtimeListener;
  readonly random: () => number;
}

/**
 * WHY: resposta diferente de 200 (o `5xx` do BFF fora, o `502` ou `503` da borda na troca da tarefa, o `401` da sessão
 * vencida) encerra o `EventSource` de vez, sem reconexão. O canal reabre um `EventSource` novo com espera crescente,
 * até o teto, e volta ao primeiro degrau a cada `ready`. O `EventSource` novo não leva o `Last-Event-ID`, por isso o
 * `ready` dele conta como volta depois da queda e a tela relê tudo.
 */
function openReopening({
  connect,
  listener,
  random,
}: ReopeningParams): RealtimeSubscription {
  let delayMs = REOPEN_FIRST_DELAY_MS;
  let timer: ReturnType<typeof setTimeout> | null = null;

  function restartDelay(): void {
    delayMs = REOPEN_FIRST_DELAY_MS;
  }

  function start(reopening: boolean): EventSourceLike {
    const next = connect();
    listen({
      source: next,
      listener,
      reopening,
      opened: restartDelay,
      closedForGood: scheduleReopen,
    });
    return next;
  }

  let source = start(false);

  function reopen(): void {
    timer = null;
    source = start(true);
  }

  function scheduleReopen(): void {
    listener.status('reconnecting');
    listener.closed();
    const wait = spreadDelay({ delayMs, random });
    delayMs = nextReopenDelay(delayMs);
    timer = setTimeout(reopen, wait);
  }

  return {
    close: () => {
      if (timer !== null) {
        clearTimeout(timer);
      }
      source.close();
    },
  };
}

const IDLE_SUBSCRIPTION: RealtimeSubscription = { close: () => undefined };

/**
 * Adaptador da porta de tempo real sobre o `EventSource`: abre `GET /panel-api/v1/realtime/stream` na própria origem
 * (o cookie vai sozinho) e traduz os eventos `ready`, `change` e `reset` e a queda da conexão. Na queda, o próprio
 * `EventSource` reconecta e devolve o `Last-Event-ID`; quando o servidor recusa a conexão de vez, o canal reabre
 * outra, com espera crescente (de 2 s até 30 s).
 *
 * NOTE: sem `EventSource` no ambiente (os testes de interface em jsdom), o canal não abre nada.
 */
export function createEventSourceChannel(
  options: EventSourceChannelOptions = {},
): RealtimeChannel {
  const { baseUrl } = options;
  const random = options.random ?? Math.random;
  const connect =
    options.connect ??
    (typeof EventSource === 'undefined' ? null : connectWithBrowser);
  return {
    open(params) {
      if (connect === null) {
        return IDLE_SUBSCRIPTION;
      }
      params.listener.status('connecting');
      const url = realtimeStreamUrl({ ...params, baseUrl });
      return openReopening({
        connect: () => connect(url),
        listener: params.listener,
        random,
      });
    },
  };
}
