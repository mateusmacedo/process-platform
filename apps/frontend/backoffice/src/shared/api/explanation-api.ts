import type { ApiResult } from './api-result';
import {
  call,
  type InWorkspace,
  withQuery,
  workspacePath,
} from './board-routes';
import type { PathExplanation } from './explanation-contract';
import { toPathExplanation } from './explanation-readers';
import type { HttpClient } from './http-client';

export interface OnCardPath extends InWorkspace {
  readonly cardId: string;
  /** Sem ela, o serviço explica a execução atual do cartão. */
  readonly runId?: string;
}

/** A explicação do caminho de um cartão, montada pelo serviço `assistance`, sem modelo. */
export interface ExplanationApi {
  readonly explain: (on: OnCardPath) => Promise<ApiResult<PathExplanation>>;
}

function explanationPath({ workspaceId, cardId, runId }: OnCardPath): string {
  const query = new URLSearchParams({ cardId });
  if (runId !== undefined) {
    query.set('runId', runId);
  }
  const path = `${workspacePath({ workspaceId })}/assistance/explanations`;
  return withQuery({ path, query });
}

export function createExplanationApi(client: HttpClient): ExplanationApi {
  return {
    explain: (on) =>
      call({
        client,
        request: { method: 'GET', path: explanationPath(on) },
        read: toPathExplanation,
      }),
  };
}
