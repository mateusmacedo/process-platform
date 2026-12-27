import type { ApiError } from '@/shared/api/api-result';
import {
  processErrorCode,
  processErrorMessage,
} from '@/shared/api/process-errors';

export interface ReadingFailure {
  readonly message: string;
  /** Falha de rede ou do servidor: o mesmo envio pode dar certo. */
  readonly retryable: boolean;
}

const RETRYABLE: ReadonlySet<ApiError['kind']> = new Set([
  'network',
  'timeout',
  'server',
]);

const PAYLOAD_TOO_LARGE = 413;

/** O 413 que não é da rota do contrato não tem `code` que a tela conheça. */
function refusalMessage(error: ApiError): string {
  const own = processErrorCode(error)?.startsWith('contract_');
  return error.status === PAYLOAD_TOO_LARGE && !own
    ? 'O arquivo é grande demais para enviar. Escolha um arquivo menor.'
    : processErrorMessage(error);
}

export function readingFailure(error: ApiError): ReadingFailure {
  return {
    message: refusalMessage(error),
    retryable: RETRYABLE.has(error.kind),
  };
}
