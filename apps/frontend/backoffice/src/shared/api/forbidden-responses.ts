import type { ApiResult } from './api-result';
import type { HttpClient } from './http-client';

const FORBIDDEN = 403;
const WORKSPACE_PATH = /^\/v1\/workspaces\/([^/?]+)/;

/** Recebe o segmento do caminho que identifica o espaço, ainda codificado. */
export type ForbiddenListener = (workspaceSegment: string) => void;

const listeners = new Set<ForbiddenListener>();

/** Ouve os `403` de caminhos de um espaço; devolve como parar de ouvir. */
export function onWorkspaceForbidden(listener: ForbiddenListener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

interface Watched<T> {
  readonly path: string;
  readonly result: ApiResult<T>;
}

function reported<T>({ path, result }: Watched<T>): ApiResult<T> {
  const segment = WORKSPACE_PATH.exec(path)?.[1];
  if (!result.ok && result.error.status === FORBIDDEN && segment) {
    for (const listener of listeners) {
      listener(segment);
    }
  }
  return result;
}

/** O cliente que avisa quando um serviço recusa o acesso num caminho de um espaço. O resultado não muda. */
export function withForbiddenReport(client: HttpClient): HttpClient {
  return {
    request: async (request) =>
      reported({ path: request.path, result: await client.request(request) }),
    download: async (path) =>
      reported({ path, result: await client.download(path) }),
  };
}
