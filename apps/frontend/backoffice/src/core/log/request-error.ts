import type { Instrumentation } from 'next';

import { summaryOf } from './error-summary';
import { markAsLogged } from './next-console';
import { type ServerLogLine, writeServerLog } from './server-log';

/** O que o Next entrega de um pedido que falhou: o erro, o pedido e onde ele parou. */
type RequestFailure = Parameters<Instrumentation.onRequestError>;
type FailedRequest = RequestFailure[1];

const REQUEST_ID_HEADER = 'x-request-id';
/** O mesmo formato que o BFF e os serviços aceitam; fora dele o id é trocado por um novo. */
const REQUEST_ID_PATTERN = /^[A-Za-z0-9._-]{1,64}$/;

function requestIdOf({ headers }: FailedRequest): string {
  const received = headers[REQUEST_ID_HEADER];
  if (typeof received === 'string' && REQUEST_ID_PATTERN.test(received)) {
    return received;
  }
  return crypto.randomUUID();
}

function isRouteSegment(segment: string): boolean {
  const isGroup = segment.startsWith('(') && segment.endsWith(')');
  return segment !== '' && !isGroup;
}

/** O endereço da rota a partir do arquivo dela: `/(painel)/quadro/page` vira `/quadro`. */
export function routeOf(routePath: string): string {
  const withoutFile = routePath.replace(/\/(?:page|route)$/, '');
  return `/${withoutFile.split('/').filter(isRouteSegment).join('/')}`;
}

/** A linha de log de um pedido que o servidor do painel não conseguiu atender. */
export function requestErrorLine(
  ...[error, request, context]: RequestFailure
): ServerLogLine {
  return {
    message: 'Falha ao atender um pedido do painel',
    requestId: requestIdOf(request),
    method: request.method,
    route: routeOf(context.routePath),
    kind: context.routeType,
    ...summaryOf(error),
  };
}

export function logRequestError(...failure: RequestFailure): void {
  const [error] = failure;
  markAsLogged(error);
  writeServerLog('error', requestErrorLine(...failure));
}
