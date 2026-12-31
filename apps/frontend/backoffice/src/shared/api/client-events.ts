import { type Batch, createEventQueue } from './client-event-queue';
import { apiRouteOf } from './client-event-routes';
import type {
  ClientErrorEvent,
  ClientFailure,
  ClientMeasure,
  ErrorEventFields,
} from './client-event-types';

/** A rota do BFF que recebe o relato; o contrato é o OpenAPI dele. */
export const CLIENT_EVENTS_ROUTE = '/panel-api/v1/client-events';

export { RETRY_DELAY_MS, SEND_DELAY_MS } from './client-event-queue';

export const MAX_EVENTS_PER_REPORT = 10;
export const MAX_EVENTS_PER_TAB = 20;
export const MAX_MEASURES_PER_TAB = 60;
export const REPEAT_INTERVAL_MS = 60_000;
/** O maior valor que o contrato aceita: um computador suspenso soma horas à espera. */
export const MAX_DURATION_MS = 600_000;

const ERROR_NAME = /^[A-Za-z][A-Za-z0-9]{0,63}$/;
const DIGEST = /^[A-Za-z0-9@_-]{1,64}$/;
const UNNAMED_ERROR = 'UnknownError';

export type ClientEvent = ClientFailure | ClientMeasure;

/** O evento com o espaço em uso quando ele aconteceu, que pode não ser o do momento do envio. */
interface PendingEvent {
  readonly event: ClientEvent;
  readonly workspaceId?: string;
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
  /** O modelo da rota do caminho, ou da tela aberta agora sem ele. */
  readonly screenRoute: (path?: string) => string;
  /** O workspace em uso, se a sessão já o tem. */
  readonly workspaceId: () => string | undefined;
}

/** O relato de uma aba: junta os eventos, respeita os limites e envia ao BFF. */
export interface ClientEventReporter {
  readonly report: (event: ClientEvent) => void;
  readonly screenRoute: (path?: string) => string;
  /** Envia já as medidas e os erros que esperam a vez, porque a página está fechando. */
  readonly leave: () => void;
  readonly stop: () => void;
}

function isMeasure(event: ClientEvent): event is ClientMeasure {
  return (
    event.kind === 'web_vital' ||
    event.kind === 'screen_ready' ||
    event.kind === 'simulation_verified' ||
    event.kind === 'recheck_blocked' ||
    event.kind === 'action_abandoned'
  );
}

function signatureOf(event: ClientFailure): string {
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
function nextBatch(pending: readonly PendingEvent[]): Batch<PendingEvent> {
  const workspaceId = pending[0]?.workspaceId;
  const other = pending.findIndex((item) => item.workspaceId !== workspaceId);
  const sameSpace = other === -1 ? pending.length : other;
  const size = Math.min(sameSpace, MAX_EVENTS_PER_REPORT);
  return { items: pending.slice(0, size), rest: pending.slice(size) };
}

const leaveListeners = new Set<() => void>();

/** Avisa antes de o relato sair com a página, para quem ainda tem o que contar; devolve como desistir do aviso. */
export function onPageLeave(listener: () => void): () => void {
  leaveListeners.add(listener);
  return () => {
    leaveListeners.delete(listener);
  };
}

/**
 * O relato de uma aba, em duas filas: os erros, o mesmo uma vez por minuto e até 20 por aba, e as medidas, todas até 60
 * por aba. Cada envio leva até 10, de uma fila só.
 *
 * WHY: a cota das medidas é separada para uma navegação intensa não calar os erros; e a medida igual não é descartada,
 * porque cada abertura de tela é uma observação do percentil.
 */
export function createClientEventReporter(
  source: ClientEventSource,
): ClientEventReporter {
  const lastReportedAt = new Map<string, number>();

  async function send(items: readonly PendingEvent[]): Promise<void> {
    const { appVersion } = source;
    const workspaceId = items[0]?.workspaceId;
    const events = items.map((item) => item.event);
    await postReport(JSON.stringify({ appVersion, workspaceId, events }));
  }

  const errors = createEventQueue<PendingEvent>({
    capacity: MAX_EVENTS_PER_TAB,
    batchOf: nextBatch,
    send,
  });
  const measures = createEventQueue<PendingEvent>({
    capacity: MAX_MEASURES_PER_TAB,
    batchOf: nextBatch,
    send,
  });

  function repeats(event: ClientFailure): boolean {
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
    for (const listener of leaveListeners) {
      listener();
    }
    errors.discard((item) => item.event.kind === 'request_failed');
    errors.flush();
    measures.flushAll();
  }

  /** WHY: o navegador entrega CLS e INP quando a página se esconde, e pode não haver um segundo depois. */
  function addMeasure(item: PendingEvent): void {
    measures.add(item);
    if (document.visibilityState === 'hidden') {
      measures.flushAll();
    }
  }

  return {
    report: (event) => {
      const item = { event, workspaceId: source.workspaceId() };
      if (isMeasure(event)) {
        addMeasure(item);
        return;
      }
      if (errors.hasRoom() && !repeats(event)) {
        errors.add(item);
      }
    },
    screenRoute: source.screenRoute,
    leave,
    stop: () => {
      errors.stop();
      measures.stop();
    },
  };
}

let active: ClientEventReporter | null = null;

/** O evento ainda sem a rota da tela, que só o relato ligado conhece. */
type EventOfScreen = (reporter: ClientEventReporter) => ClientEvent;

interface HeldEvent {
  readonly path: string;
  readonly eventOf: EventOfScreen;
  readonly measure: boolean;
}

let held: readonly HeldEvent[] = [];

/**
 * WHY: o relato só liga quando a configuração e a sessão chegam, e a tela pede os dados antes disso; o que falha nesse
 * intervalo espera por ele, em vez de sumir. Medida e erro têm cada um o seu teto de espera.
 */
function reportOrHold(eventOf: EventOfScreen, measure = false): void {
  if (active !== null) {
    active.report(eventOf(active));
    return;
  }
  const sameKind = held.filter((item) => item.measure === measure);
  if (sameKind.length < MAX_EVENTS_PER_REPORT) {
    held = [...held, { path: window.location.pathname, eventOf, measure }];
  }
}

/** NOTE: a falha de outra tela, como a de entrar, não tinha a quem ser contada e não sai com a rota errada. */
function reportHeldEvents(reporter: ClientEventReporter): void {
  const { pathname } = window.location;
  const waiting = held;
  held = [];
  for (const { path, eventOf, measure } of waiting) {
    if (measure || path === pathname) {
      reporter.report(eventOf(reporter));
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
  reportOrHold((reporter) => ({
    kind,
    route: reporter.screenRoute(),
    ...fields,
  }));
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
  reportOrHold((reporter) => ({
    kind: 'request_failed',
    route: reporter.screenRoute(),
    method,
    apiRoute,
    reason,
    durationMs: Math.min(durationMs, MAX_DURATION_MS),
  }));
}

/** Monta a medida com o modelo da rota, que só o relato ligado conhece. */
export type MeasureOfRoute = (route: string) => ClientMeasure;

/** Relata uma medida do navegador, na rota do caminho em que ela aconteceu. */
export function reportMeasure(path: string, measureOf: MeasureOfRoute): void {
  reportOrHold((reporter) => measureOf(reporter.screenRoute(path)), true);
}
