import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import { call, withQuery } from './board-routes';
import type { HttpClient } from './http-client';
import type { ProcessDraft, RevisionSummary } from './process-contract';
import { toProcessDraft, toRevisionPage } from './process-contract-readers';
import type { OnProcess } from './process-params';
import { processPath } from './process-requests';

const REVISIONS_PER_PAGE = 50;

export interface DraftHistoryListing extends OnProcess {
  readonly cursor?: string;
}

export interface OnRevision extends OnProcess {
  readonly number: number;
}

export interface RevisionRestoring extends OnRevision {
  /** O id da revisão corrente, que vai no `If-Match`. */
  readonly revisionId: string;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/** O histórico do rascunho de um processo, no serviço `process`. */
export interface DraftHistoryRequests {
  readonly listRevisionPage: (
    listing: DraftHistoryListing,
  ) => Promise<ApiResult<Page<RevisionSummary>>>;
  readonly readRevision: (on: OnRevision) => Promise<ApiResult<ProcessDraft>>;
  /** `412 precondition_failed` quando o rascunho já não é o da revisão informada. */
  readonly restoreRevision: (
    restoring: RevisionRestoring,
  ) => Promise<ApiResult<ProcessDraft>>;
}

function revisionsPath(on: OnProcess): string {
  return `${processPath(on)}/draft/revisions`;
}

export function createDraftHistoryRequests(
  client: HttpClient,
): DraftHistoryRequests {
  return {
    listRevisionPage: (listing) => {
      const query = new URLSearchParams({ limit: `${REVISIONS_PER_PAGE}` });
      if (listing.cursor !== undefined) {
        query.set('cursor', listing.cursor);
      }
      const path = withQuery({ path: revisionsPath(listing), query });
      return call({
        client,
        request: { method: 'GET', path },
        read: toRevisionPage,
      });
    },
    readRevision: (on) =>
      call({
        client,
        request: { method: 'GET', path: `${revisionsPath(on)}/${on.number}` },
        read: toProcessDraft,
      }),
    restoreRevision: (restoring) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${revisionsPath(restoring)}/${restoring.number}/restore`,
          ifMatch: restoring.revisionId,
          idempotencyKey: restoring.idempotencyKey,
        },
        read: toProcessDraft,
      }),
  };
}
