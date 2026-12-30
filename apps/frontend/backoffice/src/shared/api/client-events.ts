import { apiRouteOf } from './client-event-routes';

/** A rota do BFF que recebe o relato; o contrato é o OpenAPI dele. */
export const CLIENT_EVENTS_ROUTE = '/panel-api/v1/client-events';

export const MAX_EVENTS_PER_REPORT = 10;
export const MAX_EVENTS_PER_TAB = 20;
export const REPEAT_INTERVAL_MS = 60_000;
export const SEND_DELAY_MS = 1_000;
export const RETRY_DELAY_MS = 30_000;
const MAX_SEND_ATTEMPTS = 5;
/** O maior valor que o contrato aceita: um computador suspenso soma horas à espera. */
const MAX_DURATION_MS = 600_000;

const ERROR_NAME = /^[A-Za-z][A-Za-z0-9]{0,63}$/;
const DIGEST = /^[A-Za-z0-9@_-]{1,64}$/;
const UNNAMED_ERROR = 'UnknownError';

interface ErrorEventFields {
  readonly errorName: string;
  readonly digest?: string;
}

interface ClientErrorEvent extends ErrorEventFields {
  readonly kind: 'screen_error' | 'script_error';
  readonly route: string;
}

interface ClientRequestFailedEvent {
  readonly kind: 'request_failed';
  readonly route: string;
  readonly method: string;
  readonly apiRoute: string;
  readonly reason: 'network' | 'timeout';
  readonly durationMs: number;
}

export type ClientEvent = ClientErrorEvent | ClientRequestFailedEvent;

/** O evento com o espaço em uso quando ele aconteceu, que pode não ser o do momento do envio. */
interface PendingEvent {
  readonly event: ClientEvent;
  readonly workspaceId?: string;
}

interface Batch {
  readonly items: readonly PendingEvent[];
  readonly rest: readonly PendingEvent[];
}

/** O pedido que não chegou ao BFF ou não teve resposta a tempo. */
export interface RequestFailure {
  readonly method: string;
  /** O endereço chamado; só o modelo da rota dele sai do navegador. */
  readonly url: string;
  readonly reason: 'network' | 'timeout';
  readonly durationMs: number;
}

export interface ClientEventSource {
  readonly appVersion: string;
  /** O modelo da rota da tela aberta agora. */
  readonly screenRoute: () => string;
  /** O workspace em uso, se a sessão já o tem. */
  readonly workspaceId: () => string | undefined;
}

/** O relato de uma aba: junta os eventos, respeita os limites e envia ao BFF. */
export interface ClientEventReporter {
  readonly report: (event: ClientEvent) => void;
  readonly screenRoute: () => string;
  /** Envia já os erros que esperam a vez, porque a página está fechando. */
  readonly leave: () => void;
  readonly stop: () => void;
}

function signatureOf(event: ClientEvent): string {
  const { kind, route } = event;
  return event.kind === 'request_failed'
    ? [kind, route, event.method, event.apiRoute, event.reason].join(' ')
    : [kind, route, event.errorName, event.digest].join(' ');
}

/**
 * WHY: `keepalive` deixa o envio terminar depois que a página fecha. O `fetch` é chamado direto, e não pelo cliente
 * HTTP do painel, para a falha do relato não gerar outro relato.
 */
async function postReport(body: string): Promise<void> {
  await globalThis.fetch(CLIENT_EVENTS_ROUTE, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body,
    keepalive: true,
    cache: 'no-store',
  });
}

/** Os primeiros eventos da fila que são do mesmo espaço, porque o relato leva um espaço só. */
function nextBatch(pending: readonly PendingEvent[]): Batch {
  const workspaceId = pending[0]?.workspaceId;
  const other = pending.findIndex((item) => item.workspaceId !== workspaceId);
  const sameSpace = other === -1 ? pending.length : other;
  const size = Math.min(sameSpace, MAX_EVENTS_PER_REPORT);
  return { items: pending.slice(0, size), rest: pending.slice(size) };
}

/**
 * O relato de uma aba: o mesmo erro uma vez por minuto, até 20 por aba e até 10 por envio.
 *
 * WHY: o pedido falha justamente quando a rede ou o BFF caiu, e o relato dele falha junto; o que não saiu volta para a
 * fila e tenta de novo mais tarde, um número limitado de vezes. Qualquer resposta do BFF, mesmo a recusa, encerra o
 * assunto.
 */
export function createClientEventReporter(
  source: ClientEventSource,
): ClientEventReporter {
  const lastReportedAt = new Map<string, number>();
  let pending: readonly PendingEvent[] = [];
  let accepted = 0;
  let failedAttempts = 0;
  let timer: ReturnType<typeof setTimeout> | undefined;
  let stopped = false;

  function schedule(delayMs: number): void {
    if (timer === undefined && !stopped) {
      timer = setTimeout(flush, delayMs);
    }
  }

  function giveBack(items: readonly PendingEvent[]): void {
    failedAttempts += 1;
    if (failedAttempts < MAX_SEND_ATTEMPTS) {
      pending = [...items, ...pending];
      schedule(RETRY_DELAY_MS);
    }
  }

  async function send(items: readonly PendingEvent[]): Promise<void> {
    const { appVersion } = source;
    const workspaceId = items[0]?.workspaceId;
    const events = items.map((item) => item.event);
    try {
      await postReport(JSON.stringify({ appVersion, workspaceId, events }));
      failedAttempts = 0;
    } catch {
      giveBack(items);
    }
  }

  function flush(): void {
    clearTimeout(timer);
    timer = undefined;
    const { items, rest } = nextBatch(pending);
    pending = rest;
    if (items.length > 0) {
      void send(items);
    }
    if (pending.length > 0) {
      schedule(SEND_DELAY_MS);
    }
  }

  function repeats(event: ClientEvent): boolean {
    const signature = signatureOf(event);
    const now = Date.now();
    const last = lastReportedAt.get(signature);
    if (last !== undefined && now - last < REPEAT_INTERVAL_MS) {
      return true;
    }
    lastReportedAt.set(signature, now);
    return false;
  }

  /**
   * WHY: ao sair da página, o navegador interrompe os pedidos em andamento, e o `fetch` rejeita como se a rede tivesse
   * caído; o pedido que falhou no último instante é a saída, e não uma falha.
   */
  function leave(): void {
    pending = pending.filter((item) => item.event.kind !== 'request_failed');
    flush();
  }

  return {
    report: (event) => {
      if (stopped || accepted >= MAX_EVENTS_PER_TAB || repeats(event)) {
        return;
      }
      accepted += 1;
      pending = [...pending, { event, workspaceId: source.workspaceId() }];
      schedule(SEND_DELAY_MS);
    },
    screenRoute: source.screenRoute,
    leave,
    stop: () => {
      flush();
      stopped = true;
      clearTimeout(timer);
    },
  };
}

let active: ClientEventReporter | null = null;

/** O evento ainda sem a rota da tela, que só o relato ligado conhece. */
type EventOfScreen = (route: string) => ClientEvent;

interface HeldEvent {
  readonly path: string;
  readonly eventOf: EventOfScreen;
}

let held: readonly HeldEvent[] = [];

/**
 * WHY: o relato só liga quando a configuração e a sessão chegam, e a tela pede os dados antes disso; o que falha nesse
 * intervalo espera por ele, em vez de sumir.
 */
function reportOrHold(eventOf: EventOfScreen): void {
  if (active !== null) {
    active.report(eventOf(active.screenRoute()));
    return;
  }
  if (held.length < MAX_EVENTS_PER_REPORT) {
    held = [...held, { path: window.location.pathname, eventOf }];
  }
}

/** NOTE: a falha de outra tela, como a de entrar, não tinha a quem ser contada e não sai com a rota errada. */
function reportHeldEvents(reporter: ClientEventReporter): void {
  const { pathname } = window.location;
  const waiting = held;
  held = [];
  for (const { path, eventOf } of waiting) {
    if (path === pathname) {
      reporter.report(eventOf(reporter.screenRoute()));
    }
  }
}

/** Liga o relato da aba; a função devolvida o desliga. O que falha sem ele ligado espera o próximo, na mesma tela. */
export function activateReporter(reporter: ClientEventReporter): () => void {
  active = reporter;
  reportHeldEvents(reporter);
  return () => {
    reporter.stop();
    if (active === reporter) {
      active = null;
    }
  };
}

function errorFields(error: unknown): ErrorEventFields {
  if (typeof error !== 'object' || error === null) {
    return { errorName: UNNAMED_ERROR };
  }
  const { name, digest } = error as { name?: unknown; digest?: unknown };
  const errorName =
    typeof name === 'string' && ERROR_NAME.test(name) ? name : UNNAMED_ERROR;
  return typeof digest === 'string' && DIGEST.test(digest)
    ? { errorName, digest }
    : { errorName };
}

function reportError(kind: ClientErrorEvent['kind'], error: unknown): void {
  const fields = errorFields(error);
  reportOrHold((route) => ({ kind, route, ...fields }));
}

/** Relata a tela que quebrou. A mensagem e a pilha do erro ficam no navegador. */
export function reportScreenError(error: unknown): void {
  reportError('screen_error', error);
}

/** Relata o erro que aconteceu fora do desenho da tela. */
export function reportScriptError(error: unknown): void {
  reportError('script_error', error);
}

/** Relata o pedido que nem teve resposta: o BFF não o viu, e só o navegador pode contar. */
export function reportRequestFailure(failure: RequestFailure): void {
  const { method, url, reason, durationMs } = failure;
  const apiRoute = apiRouteOf(url);
  reportOrHold((route) => ({
    kind: 'request_failed',
    route,
    method,
    apiRoute,
    reason,
    durationMs: Math.min(durationMs, MAX_DURATION_MS),
  }));
}
