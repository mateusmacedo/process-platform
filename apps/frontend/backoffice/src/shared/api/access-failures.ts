import {
  type ApiResult,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';
import type { HttpClient } from './http-client';

const UNAUTHORIZED = 401;
const FORBIDDEN = 403;

/** O `code` de quando o serviço não conseguiu perguntar as permissões ao `access`. */
export const ACCESS_UNAVAILABLE = 'access_unavailable';

const ACCESS_UNAVAILABLE_MESSAGE =
  'Não foi possível conferir suas permissões agora. Tente de novo em instantes.';

export type SessionExpiredListener = () => void;

const listeners = new Set<SessionExpiredListener>();

/** Ouve o `401` de um pedido do painel ou da administração de acesso; devolve como parar de ouvir. */
export function onSessionExpired(listener: SessionExpiredListener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

function reportExpiry(): void {
  for (const listener of listeners) {
    listener();
  }
}

function withAccessMessage<T>(result: ApiResult<T>): ApiResult<T> {
  if (result.ok) {
    return result;
  }
  const { error } = result;
  if (error.status === UNAUTHORIZED) {
    reportExpiry();
    return {
      ok: false,
      error: { ...error, message: SESSION_EXPIRED_MESSAGE },
    };
  }
  if (error.status === FORBIDDEN && error.problem) {
    return { ok: false, error: { ...error, message: error.problem.title } };
  }
  if (error.problem?.type === ACCESS_UNAVAILABLE) {
    const message = supportedText({ text: ACCESS_UNAVAILABLE_MESSAGE, error });
    return { ok: false, error: { ...error, message } };
  }
  return result;
}

/**
 * O cliente que traduz as falhas de acesso que valem para qualquer tela: a sessão que acabou, com aviso a quem ouve, a
 * recusa, com a mensagem do servidor, e o `access` sem resposta.
 */
export function withAccessFailures(client: HttpClient): HttpClient {
  return {
    request: async (request) =>
      withAccessMessage(await client.request(request)),
    download: async (path) => withAccessMessage(await client.download(path)),
  };
}
