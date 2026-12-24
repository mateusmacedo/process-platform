import type { ApiError } from '@/shared/api/api-result';

const NOT_FOUND = 404;
const CONFLICT = 409;

/** A recusa diz que o espaço mudou desde a leitura: a tela precisa ler de novo para mostrar o que vale agora. */
export function changedSinceReading(error: ApiError): boolean {
  return error.status === CONFLICT || error.status === NOT_FOUND;
}
