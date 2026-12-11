import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import {
  call,
  type InWorkspace,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient } from './http-client';
import {
  type RunData,
  type RunLifecycle,
  type TimelineEntry,
  toRun,
  toRunPage,
  toTimelinePage,
} from './run-contract';

export interface RunsListing extends InWorkspace {
  /** O ciclo de vida das execuções; sem ele, todas. */
  readonly state?: RunLifecycle;
  readonly cursor?: string;
}

export interface CardRunsListing extends InWorkspace {
  readonly cardId: string;
  readonly cursor?: string;
}

export interface OnRun extends InWorkspace {
  readonly runId: string;
}

export interface TimelineListing extends OnRun {
  readonly cursor?: string;
}

/** O pedido de cancelar, pausar ou retomar, com a chave da intenção, repetida em cada nova tentativa. */
export interface RunIntervention extends OnRun {
  readonly idempotencyKey: string;
  /** O motivo, até 500 caracteres; vazio vale como sem motivo. */
  readonly reason?: string;
}

/** As execuções do serviço `run`, pelo BFF, na própria origem (`/panel-api/v1/workspaces/{ws}/runs`). */
export interface RunApi {
  readonly listRuns: (
    listing: RunsListing,
  ) => Promise<ApiResult<Page<RunData>>>;
  readonly listCardRuns: (
    listing: CardRunsListing,
  ) => Promise<ApiResult<Page<RunData>>>;
  /** A execução; `404` enquanto o início está pendente. */
  readonly viewRun: (run: OnRun) => Promise<ApiResult<RunData>>;
  readonly listTimeline: (
    listing: TimelineListing,
  ) => Promise<ApiResult<Page<TimelineEntry>>>;
  readonly cancelRun: (
    intervention: RunIntervention,
  ) => Promise<ApiResult<RunData>>;
  readonly pauseRun: (
    intervention: RunIntervention,
  ) => Promise<ApiResult<RunData>>;
  readonly resumeRun: (
    intervention: RunIntervention,
  ) => Promise<ApiResult<RunData>>;
}

function runsPath(on: InWorkspace): string {
  return `${workspacePath(on)}/runs`;
}

function runPath(on: OnRun): string {
  return `${runsPath(on)}/${segment(on.runId)}`;
}

function cursorQuery(cursor: string | undefined): URLSearchParams {
  const query = new URLSearchParams();
  if (cursor) {
    query.set('cursor', cursor);
  }
  return query;
}

function listingPath(listing: RunsListing): string {
  const query = cursorQuery(listing.cursor);
  if (listing.state) {
    query.set('state', listing.state);
  }
  return withQuery({ path: runsPath(listing), query });
}

function cardRunsPath(listing: CardRunsListing): string {
  const path = `${workspacePath(listing)}/cards/${segment(listing.cardId)}/runs`;
  return withQuery({ path, query: cursorQuery(listing.cursor) });
}

function timelinePath(listing: TimelineListing): string {
  const path = `${runPath(listing)}/timeline`;
  return withQuery({ path, query: cursorQuery(listing.cursor) });
}

interface InterventionParams {
  readonly client: HttpClient;
  readonly intervention: RunIntervention;
  /** O recurso do pedido: `cancellations`, `pauses` ou `resumptions`. */
  readonly resource: string;
}

function intervene({
  client,
  intervention,
  resource,
}: InterventionParams): Promise<ApiResult<RunData>> {
  const reason = intervention.reason?.trim() ?? '';
  return call({
    client,
    request: {
      method: 'POST',
      path: `${runPath(intervention)}/${resource}`,
      body: { reason: reason === '' ? null : reason },
      idempotencyKey: intervention.idempotencyKey,
    },
    read: toRun,
  });
}

/** O cliente de execuções sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createRunApi(client: HttpClient): RunApi {
  return {
    listRuns: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toRunPage,
      }),
    listCardRuns: (listing) =>
      call({
        client,
        request: { method: 'GET', path: cardRunsPath(listing) },
        read: toRunPage,
      }),
    viewRun: (run) =>
      call({
        client,
        request: { method: 'GET', path: runPath(run) },
        read: toRun,
      }),
    listTimeline: (listing) =>
      call({
        client,
        request: { method: 'GET', path: timelinePath(listing) },
        read: toTimelinePage,
      }),
    cancelRun: (intervention) =>
      intervene({ client, intervention, resource: 'cancellations' }),
    pauseRun: (intervention) =>
      intervene({ client, intervention, resource: 'pauses' }),
    resumeRun: (intervention) =>
      intervene({ client, intervention, resource: 'resumptions' }),
  };
}
