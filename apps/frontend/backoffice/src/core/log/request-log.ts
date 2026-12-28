import { subscribe } from 'node:diagnostics_channel';
import type { IncomingMessage, ServerResponse } from 'node:http';

import { receivedRequestId } from './request-id';
import { type ServerLogLine, writeServerLog } from './server-log';

/** O que o Node publica quando um pedido chega e quando a resposta termina. */
interface HttpExchange {
  readonly request: IncomingMessage;
  readonly response: ServerResponse;
}

const HEALTH_PATH = '/health';
const STATIC_FILES_PATH = '/_next/static';
const OTHER_ROUTE = 'outra';
const LONGEST_ROUTE = 64;
const FIRST_FAILURE_STATUS = 400;

const startedAt = new WeakMap<IncomingMessage, number>();

function pathOf({ url = '/' }: IncomingMessage): string {
  return url.split('?', 1)[0];
}

/**
 * A rota do pedido, ou `outra`.
 *
 * WHY: as rotas do painel são só palavras e hífens. Um caminho com outra coisa foi digitado ou forjado por alguém e pode
 * trazer dado de uma pessoa.
 */
function routeOf(path: string): string {
  if (path.startsWith(STATIC_FILES_PATH)) {
    return STATIC_FILES_PATH;
  }
  const isPanelRoute = path.length <= LONGEST_ROUTE && /^[a-z/-]+$/.test(path);
  return isPanelRoute ? path : OTHER_ROUTE;
}

/**
 * WHY: a saúde é pedida a cada poucos segundos, e uma tela pede dezenas de arquivos. O arquivo que falta entra, porque
 * ele é o sinal de uma troca de versão que quebrou a aba de alguém.
 */
function isWorthLogging(path: string, status: number): boolean {
  if (path.startsWith(HEALTH_PATH)) {
    return false;
  }
  return !path.startsWith(STATIC_FILES_PATH) || status >= FIRST_FAILURE_STATUS;
}

function durationSince(start: number | undefined): number | undefined {
  return start === undefined
    ? undefined
    : Math.round(performance.now() - start);
}

function requestLine({ request, response }: HttpExchange): ServerLogLine {
  return {
    message: 'Pedido atendido',
    requestId: receivedRequestId(request.headers),
    method: request.method,
    route: routeOf(pathOf(request)),
    status: response.statusCode,
    durationMs: durationSince(startedAt.get(request)),
  };
}

function rememberStart(message: unknown): void {
  const { request } = message as HttpExchange;
  startedAt.set(request, performance.now());
}

function logFinished(message: unknown): void {
  const exchange = message as HttpExchange;
  const { request, response } = exchange;
  if (isWorthLogging(pathOf(request), response.statusCode)) {
    writeServerLog('info', requestLine(exchange));
  }
}

/**
 * Uma linha de log por pedido que o servidor do painel atende.
 *
 * WHY: o servidor do Next não escreve nenhuma, e não há onde pôr um middleware que veja o status final. O Node publica
 * todo pedido nestes canais, que a documentação ainda marca como não estáveis: a versão dele é fixa na imagem, e o teste
 * da imagem confere a linha.
 */
export function logRequests(): void {
  subscribe('http.server.request.start', rememberStart);
  subscribe('http.server.response.finish', logFinished);
}
