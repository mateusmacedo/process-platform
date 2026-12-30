import { type ApiResult, failed, succeeded } from './api-result';
import { call, segment, withQuery, workspacePath } from './board-routes';
import type { HttpClient, HttpRequest } from './http-client';
import {
  toIssues,
  toProcessDraft,
  toVersionSummary,
} from './process-contract-readers';
import type {
  DraftWrite,
  DraftWriting,
  OnProcess,
  OnVersion,
  ProcessChange,
  ProcessesListing,
  Publication,
  RevisionsComparing,
  VersionPublication,
} from './process-params';

const PRECONDITION_FAILED = 412;
const UNPROCESSABLE = 422;
const INVALID_GRAPH = 'invalid_graph';

export function processPath(on: OnProcess): string {
  return `${workspacePath(on)}/processes/${segment(on.processId)}`;
}

export function versionPath(on: OnVersion): string {
  return `${processPath(on)}/versions/${on.version}`;
}

export function listingPath(listing: ProcessesListing): string {
  const query = new URLSearchParams({ archived: String(listing.archived) });
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: `${workspacePath(listing)}/processes`, query });
}

export function comparisonPath(comparing: RevisionsComparing): string {
  const query = new URLSearchParams({
    from: comparing.from,
    to: comparing.to,
  });
  return withQuery({ path: `${processPath(comparing)}/comparisons`, query });
}

export function changeRequest(change: ProcessChange): HttpRequest {
  return {
    method: 'PATCH',
    path: processPath(change),
    body: { name: change.name, description: change.description },
    ifMatch: change.revision,
    idempotencyKey: change.idempotencyKey,
  };
}

/** Grava o rascunho; o `412` vira valor, com a revisão corrente relida, para quem chama escolher o que fazer. */
export async function writeDraft(
  client: HttpClient,
  writing: DraftWriting,
): Promise<ApiResult<DraftWrite>> {
  const path = `${processPath(writing)}/draft`;
  const saved = await call({
    client,
    request: {
      method: 'PUT',
      path,
      body: { document: writing.document },
      ifMatch: writing.revisionId,
      idempotencyKey: writing.idempotencyKey,
    },
    read: toProcessDraft,
  });
  if (saved.ok) {
    return succeeded({ kind: 'saved', draft: saved.value });
  }
  if (saved.error.status !== PRECONDITION_FAILED) {
    return saved;
  }
  const current = await call({
    client,
    request: { method: 'GET', path },
    read: toProcessDraft,
  });
  return current.ok
    ? succeeded({ kind: 'stale', current: current.value })
    : current;
}

/** Publica a revisão; o `422 invalid_graph` vira valor, com os problemas do grafo. */
export async function publishRevision(
  client: HttpClient,
  publication: VersionPublication,
): Promise<ApiResult<Publication>> {
  const result = await client.request({
    method: 'POST',
    path: `${processPath(publication)}/versions`,
    ifMatch: publication.revisionId,
    idempotencyKey: publication.idempotencyKey,
  });
  if (result.ok) {
    const version = toVersionSummary(result.value.body);
    return version === null
      ? failed({ kind: 'unexpected', status: result.value.status })
      : succeeded({ kind: 'published', version });
  }
  const { error } = result;
  if (error.status === UNPROCESSABLE && error.problem?.type === INVALID_GRAPH) {
    const issues = toIssues({ issues: error.problem.issues ?? [] }) ?? [];
    return succeeded({ kind: 'invalid-graph', issues });
  }
  return result;
}
