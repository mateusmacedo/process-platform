import { type ApiResult, failed, succeeded } from './api-result';
import type { HttpClient, HttpRequest } from './http-client';

const ACCESS_PREFIX = '/access';

/** Um id como parte do caminho. */
export function segment(value: string): string {
  return encodeURIComponent(value);
}

/** O que toda gravação do `access` leva: a chave da intenção, a mesma em cada nova tentativa. */
export interface Keyed {
  readonly idempotencyKey: string;
}

export interface AccessCall<T> {
  readonly client: HttpClient;
  /** O pedido com o caminho do `access`, sem o prefixo do BFF. */
  readonly request: HttpRequest;
  /** Lê o corpo da resposta; `null` é a resposta fora do formato. */
  readonly read: (body: unknown) => T | null;
}

/** Chama uma rota do `access` pelo BFF e lê o corpo; a resposta fora do formato vira erro. */
export async function call<T>(params: AccessCall<T>): Promise<ApiResult<T>> {
  const { client, request, read } = params;
  const result = await client.request({
    ...request,
    path: `${ACCESS_PREFIX}${request.path}`,
  });
  if (!result.ok) {
    return result;
  }
  const value = read(result.value.body);
  if (value === null) {
    return failed({ kind: 'unexpected', status: result.value.status });
  }
  return succeeded(value);
}

/** A leitura de quem responde sem corpo (`204`). */
export function nothing(): undefined {
  return undefined;
}
