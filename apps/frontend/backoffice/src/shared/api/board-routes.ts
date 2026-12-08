import { type ApiResult, failed, succeeded } from './api-result';
import type { HttpClient, HttpRequest } from './http-client';

/** O workspace em que o quadro mora; todo caminho do `board` começa por ele. */
export interface InWorkspace {
  readonly workspaceId: string;
}

export interface OnBoard extends InWorkspace {
  readonly boardId: string;
}

export interface OnColumn extends OnBoard {
  readonly columnId: string;
}

export interface OnCard extends InWorkspace {
  readonly cardId: string;
}

/**
 * O que todo comando leva: a chave da intenção, repetida em cada nova tentativa da mesma ação, e, nas edições, a
 * revisão lida do recurso, enviada em `If-Match`.
 */
export interface Command {
  readonly idempotencyKey: string;
  readonly revision?: number;
}

/** Os cabeçalhos de um comando: a chave da intenção e a revisão em `If-Match`. */
export type CommandHeaders = Pick<HttpRequest, 'idempotencyKey' | 'ifMatch'>;

export interface CallParams<T> {
  readonly client: HttpClient;
  readonly request: HttpRequest;
  readonly read: (body: unknown) => T | null;
}

/** Faz a chamada e lê o corpo; o corpo fora do contrato vira a falha `unexpected`. */
export async function call<T>(params: CallParams<T>): Promise<ApiResult<T>> {
  const { client, request, read } = params;
  const result = await client.request(request);
  if (!result.ok) {
    return result;
  }
  const value = read(result.value.body);
  if (value === null) {
    return failed({ kind: 'unexpected', status: result.value.status });
  }
  return succeeded(value);
}

export type RevisionCallParams = Omit<CallParams<unknown>, 'read'>;

/** Faz a chamada sem corpo de resposta e devolve a revisão nova do `ETag`; `null` sem ele. */
export async function callRevision({
  client,
  request,
}: RevisionCallParams): Promise<ApiResult<number | null>> {
  const result = await client.request(request);
  return result.ok ? succeeded(result.value.revision) : result;
}

export function nothing(): undefined {
  return undefined;
}

export function segment(value: string): string {
  return encodeURIComponent(value);
}

export function workspacePath({ workspaceId }: InWorkspace): string {
  return `/v1/workspaces/${segment(workspaceId)}`;
}

export function boardPath(on: OnBoard): string {
  return `${workspacePath(on)}/boards/${segment(on.boardId)}`;
}

export function cardPath(on: OnCard): string {
  return `${workspacePath(on)}/cards/${segment(on.cardId)}`;
}

export interface WithQueryParams {
  readonly path: string;
  readonly query: URLSearchParams;
}

export function withQuery({ path, query }: WithQueryParams): string {
  const text = query.toString();
  return text === '' ? path : `${path}?${text}`;
}

export function commandHeaders(command: Command): CommandHeaders {
  return { idempotencyKey: command.idempotencyKey, ifMatch: command.revision };
}
