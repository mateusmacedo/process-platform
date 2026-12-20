import type { ApiError } from '@/shared/api/api-result';

const FORBIDDEN_STATUS = 403;

const FORBIDDEN_TEXT =
  'Você não tem permissão para migrar as execuções deste processo.';

/** O texto de tela de uma falha de análise ou de lote; `403` ganha a mensagem de acesso negado. */
export function migrationErrorText(error: ApiError): string {
  return error.status === FORBIDDEN_STATUS ? FORBIDDEN_TEXT : error.message;
}

export function isForbidden(error: ApiError): boolean {
  return error.status === FORBIDDEN_STATUS;
}
