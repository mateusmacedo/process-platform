import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import { call, workspacePath } from './board-routes';
import type { HttpClient } from './http-client';
import type { ProcessSummary } from './process-contract';
import { toProcessPage, toProcessSummary } from './process-contract-readers';
import type {
  ProcessChange,
  ProcessCreation,
  ProcessDuplication,
  ProcessesListing,
  ProcessTransition,
} from './process-params';
import { changeRequest, listingPath, processPath } from './process-requests';

/** A lista dos processos do espaço e o ciclo de vida de cada um, no serviço `process`. */
export interface ProcessLifecycleRequests {
  readonly listProcesses: (
    listing: ProcessesListing,
  ) => Promise<ApiResult<Page<ProcessSummary>>>;
  readonly createProcess: (
    creation: ProcessCreation,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly changeProcess: (
    change: ProcessChange,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly archiveProcess: (
    transition: ProcessTransition,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly restoreProcess: (
    transition: ProcessTransition,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly duplicateProcess: (
    duplication: ProcessDuplication,
  ) => Promise<ApiResult<ProcessSummary>>;
}

export function createProcessLifecycleRequests(
  client: HttpClient,
): ProcessLifecycleRequests {
  return {
    listProcesses: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toProcessPage,
      }),
    createProcess: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${workspacePath(creation)}/processes`,
          body: {
            name: creation.name,
            description: creation.description,
            document: creation.document,
          },
          idempotencyKey: creation.idempotencyKey,
        },
        read: toProcessSummary,
      }),
    changeProcess: (change) =>
      call({ client, request: changeRequest(change), read: toProcessSummary }),
    archiveProcess: (transition) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(transition)}/archive`,
          ifMatch: transition.revision,
          idempotencyKey: transition.idempotencyKey,
        },
        read: toProcessSummary,
      }),
    restoreProcess: (transition) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(transition)}/restore`,
          ifMatch: transition.revision,
          idempotencyKey: transition.idempotencyKey,
        },
        read: toProcessSummary,
      }),
    duplicateProcess: (duplication) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(duplication)}/duplicates`,
          idempotencyKey: duplication.idempotencyKey,
        },
        read: toProcessSummary,
      }),
  };
}
