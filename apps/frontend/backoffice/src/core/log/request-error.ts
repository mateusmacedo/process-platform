import type { Instrumentation } from 'next';

import { summaryOf } from './error-summary';
import { markAsLogged } from './next-console';
import { receivedRequestId } from './request-id';
import { type ServerLogLine, writeServerLog } from './server-log';

/** O que o Next entrega de um pedido que falhou: o erro, o pedido e onde ele parou. */
type RequestFailure = Parameters<Instrumentation.onRequestError>;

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
    requestId: receivedRequestId(request.headers) ?? crypto.randomUUID(),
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
