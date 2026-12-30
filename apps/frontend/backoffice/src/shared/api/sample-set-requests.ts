import type { ApiResult } from './api-result';
import { call, nothing, segment } from './board-routes';
import type { HttpClient } from './http-client';
import type { OnProcess } from './process-params';
import { processPath } from './process-requests';
import {
  type SampleContent,
  type SampleSetData,
  type SampleSetSummary,
  toSampleSet,
  toSampleSetData,
  toSampleSets,
} from './sample-set-contract';

export interface OnSampleSet extends OnProcess {
  readonly sampleSetId: string;
}

export interface SampleSetCreation extends OnProcess, SampleContent {
  readonly name: string;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

export interface SampleSetRemoval extends OnSampleSet {
  /** A revisão lida, que vai no `If-Match`. */
  readonly revision: number;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

export interface SampleSetChange extends SampleSetRemoval, SampleContent {
  readonly name: string;
}

/** Os conjuntos de exemplo de um processo, no serviço `process`. */
export interface SampleSetRequests {
  readonly listSampleSets: (
    on: OnProcess,
  ) => Promise<ApiResult<readonly SampleSetSummary[]>>;
  readonly readSampleSet: (
    on: OnSampleSet,
  ) => Promise<ApiResult<SampleSetData>>;
  /** `409 sample_set_name_taken` ou `sample_set_limit_reached`; `413 sample_set_too_large`. */
  readonly createSampleSet: (
    creation: SampleSetCreation,
  ) => Promise<ApiResult<SampleSetSummary>>;
  readonly changeSampleSet: (
    change: SampleSetChange,
  ) => Promise<ApiResult<SampleSetSummary>>;
  readonly removeSampleSet: (
    removal: SampleSetRemoval,
  ) => Promise<ApiResult<void>>;
}

function setsPath(on: OnProcess): string {
  return `${processPath(on)}/sample-sets`;
}

function setPath(on: OnSampleSet): string {
  return `${setsPath(on)}/${segment(on.sampleSetId)}`;
}

function bodyOf({ name, start, input, answers }: SampleSetCreation) {
  return {
    name,
    ...(start === undefined ? {} : { start }),
    ...(input === undefined ? {} : { input }),
    answers,
  };
}

export function createSampleSetRequests(client: HttpClient): SampleSetRequests {
  return {
    listSampleSets: (on) =>
      call({
        client,
        request: { method: 'GET', path: setsPath(on) },
        read: toSampleSets,
      }),
    readSampleSet: (on) =>
      call({
        client,
        request: { method: 'GET', path: setPath(on) },
        read: toSampleSetData,
      }),
    createSampleSet: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: setsPath(creation),
          body: bodyOf(creation),
          idempotencyKey: creation.idempotencyKey,
        },
        read: toSampleSet,
      }),
    changeSampleSet: (change) =>
      call({
        client,
        request: {
          method: 'PUT',
          path: setPath(change),
          body: bodyOf(change),
          ifMatch: change.revision,
          idempotencyKey: change.idempotencyKey,
        },
        read: toSampleSet,
      }),
    removeSampleSet: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: setPath(removal),
          ifMatch: removal.revision,
          idempotencyKey: removal.idempotencyKey,
        },
        read: nothing,
      }),
  };
}
