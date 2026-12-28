import type { IncomingHttpHeaders } from 'node:http';

const REQUEST_ID_HEADER = 'x-request-id';
/** O mesmo formato que o BFF e os serviços aceitam; o que está fora dele não vai para o log. */
const REQUEST_ID_PATTERN = /^[A-Za-z0-9._-]{1,64}$/;

/** O identificador que veio com o pedido, quando ele tem o formato aceito. */
export function receivedRequestId(
  headers: IncomingHttpHeaders,
): string | undefined {
  const received = headers[REQUEST_ID_HEADER];
  const isAccepted =
    typeof received === 'string' && REQUEST_ID_PATTERN.test(received);
  return isAccepted ? received : undefined;
}
