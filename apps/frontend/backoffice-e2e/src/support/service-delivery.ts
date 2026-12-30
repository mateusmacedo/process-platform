import { randomUUID } from 'node:crypto';

import type { RefusalReason } from './service-refusal';
import type { ServiceAnswer } from './service-types';

/** O que o fake entrega ao navegador: status, cabeçalhos e corpo. */
export interface Delivery {
  /** A resposta que o serviço não guarda como recibo da chave. */
  readonly releasesKey?: boolean;
  readonly status: number;
  readonly headers: Record<string, string>;
  readonly body: string | Buffer;
}

/** O corpo de erro do contrato (`{"error":{"code","message","requestId"}}`). */
export function errorBody(
  { code, message, details }: RefusalReason,
  requestId: string = randomUUID(),
): string {
  return JSON.stringify({ error: { code, message, requestId, ...details } });
}

export interface Failure {
  readonly status: number;
  readonly code: string;
}

/** A falha simulada pelo e2e, no corpo de erro do contrato e com o `X-Request-Id` que o BFF põe em toda resposta. */
export function failure({ status, code }: Failure): Delivery {
  const requestId = randomUUID();
  return {
    status,
    headers: { 'content-type': 'application/json', 'x-request-id': requestId },
    body: errorBody({ code, message: 'Falha simulada pelo e2e.' }, requestId),
  };
}

/** A resposta do handler como o BFF a repassa: JSON com `ETag` ou o arquivo do anexo. */
export function deliveryOf(answer: ServiceAnswer): Delivery {
  if (answer.binary !== undefined) {
    const name = encodeURIComponent(answer.binary.name);
    return {
      status: answer.status,
      headers: {
        'content-type': answer.binary.mediaType,
        'content-disposition': `attachment; filename*=UTF-8''${name}`,
        'x-content-type-options': 'nosniff',
      },
      body: answer.binary.content,
    };
  }
  const headers: Record<string, string> = {};
  if (answer.etag !== undefined) {
    headers.etag = `"${answer.etag}"`;
  } else if (answer.revision !== undefined) {
    headers.etag = `"${answer.revision}"`;
  }
  if (answer.body === undefined) {
    return { status: answer.status, headers, body: '' };
  }
  headers['content-type'] = 'application/json';
  return {
    status: answer.status,
    headers,
    body: JSON.stringify(answer.body),
    releasesKey: answer.releasesKey,
  };
}
