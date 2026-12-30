import type { DataValues } from '@/shared/process/fields';
import type { UnknownRecord } from '@/shared/process/stored-values';
import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import {
  boardPath,
  call,
  type InWorkspace,
  type OnBoard,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import { type BindingStarts, toBoardStarts } from './board-starts-contract';
import type { HttpClient } from './http-client';
import { createRunAdHocApi, type RunAdHocApi } from './run-ad-hoc-api';
import type {
  RunData,
  RunLifecycle,
  SignalReceipt,
  TimelineEntry,
} from './run-contract';
import {
  toRun,
  toRunPage,
  toSignalReceipt,
  toTimelinePage,
} from './run-contract-readers';
import {
  type IncidentData,
  type IncidentResolutionKind,
  type IncidentState,
  type ResolutionReceipt,
  toIncidentPage,
  toResolutionReceipt,
} from './run-incident-contract';
import { type MessageReceipt, toMessageReceipt } from './run-messages-contract';
import { type OnRun, runPath, runsPath } from './run-paths';
import type { TaskAssignee } from './task-contract';

export interface RunsListing extends InWorkspace {
  /** O ciclo de vida das execuções; sem ele, todas. */
  readonly state?: RunLifecycle;
  readonly cursor?: string;
}

export interface CardRunsListing extends InWorkspace {
  readonly cardId: string;
  readonly cursor?: string;
}

/** As filhas de uma execução: as execuções que os subprocessos dela iniciaram. */
export interface ChildrenListing extends OnRun {
  readonly cursor?: string;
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

/** O sinal para uma etapa que espera um evento; a chave da intenção o identifica e se repete em cada nova tentativa. */
export interface RunSignal extends OnRun {
  readonly idempotencyKey: string;
  /** A etapa em curso que recebe o sinal (`activationId` da ativação). */
  readonly activationId: string;
  /** O evento que a etapa espera, até 500 caracteres. */
  readonly eventName: string;
}

/** A mensagem para uma etapa que a espera, por ela mesma ou por uma borda; a chave da intenção a identifica. */
export interface RunMessage extends OnRun {
  readonly idempotencyKey: string;
  /** A etapa em curso que recebe a mensagem (`activationId` da espera). */
  readonly activationId: string;
  readonly messageName: string;
  /** Os dados da mensagem, pelo nome do campo da estrutura dela; sem eles, ela chega sem dados. */
  readonly values?: UnknownRecord;
}

export interface IncidentsListing extends InWorkspace {
  /** A situação dos incidentes; sem ela, todos. A tela de intervenções lê só os abertos. */
  readonly state?: IncidentState;
  readonly cursor?: string;
}

/** O pedido de resolver um incidente, com a chave da intenção, repetida em cada nova tentativa. */
export interface IncidentResolution extends OnRun {
  readonly idempotencyKey: string;
  readonly incidentId: string;
  readonly kind: IncidentResolutionKind;
  /** A saída por onde a etapa segue no `skip`, quando ela tem escolhas. */
  readonly exit?: string;
  /** Os valores do `confirm`, pelo id do campo. */
  readonly values?: DataValues;
  /** O novo responsável da tarefa no `reassign`. */
  readonly assignee?: TaskAssignee;
  readonly note?: string;
  /** A exceção à conferência por API no `confirm`; pede `executions:override-check`. */
  readonly override?: CheckOverrideRequest;
}

export interface CheckOverrideRequest {
  readonly justification: string;
}

/** As execuções do serviço `run`, pelo BFF, na própria origem (`/panel-api/v1/workspaces/{ws}/runs`). */
export interface RunApi extends RunAdHocApi {
  readonly listRuns: (
    listing: RunsListing,
  ) => Promise<ApiResult<Page<RunData>>>;
  readonly listCardRuns: (
    listing: CardRunsListing,
  ) => Promise<ApiResult<Page<RunData>>>;
  /** A execução; `404` enquanto o início está pendente. */
  readonly viewRun: (run: OnRun) => Promise<ApiResult<RunData>>;
  /** As execuções filhas da execução, no mesmo formato de página da lista de execuções. */
  readonly listChildren: (
    listing: ChildrenListing,
  ) => Promise<ApiResult<Page<RunData>>>;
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
  /** Os Inícios por evento que os vínculos do quadro inscreveram, com o próximo disparo e a última ocorrência. */
  readonly listBoardStarts: (
    board: OnBoard,
  ) => Promise<ApiResult<readonly BindingStarts[]>>;
  /** Registra o sinal: o serviço o aceita (`202`) e o processo o aplica depois, ou recusa com `activation_not_waiting`. */
  readonly sendSignal: (signal: RunSignal) => Promise<ApiResult<SignalReceipt>>;
  /** Registra a mensagem: o serviço a aceita (`202`) e o processo a aplica depois, ou recusa com o `code` do motivo. */
  readonly sendMessage: (
    message: RunMessage,
  ) => Promise<ApiResult<MessageReceipt>>;
  /** Os incidentes do workspace: as etapas que pararam e esperam uma pessoa resolver. */
  readonly listIncidents: (
    listing: IncidentsListing,
  ) => Promise<ApiResult<Page<IncidentData>>>;
  /** Resolve o incidente: o serviço aceita (`202`) e o processo aplica depois, ou recusa com o `code` do motivo. */
  readonly resolveIncident: (
    resolution: IncidentResolution,
  ) => Promise<ApiResult<ResolutionReceipt>>;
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

function childrenPath(listing: ChildrenListing): string {
  const path = `${runPath(listing)}/children`;
  return withQuery({ path, query: cursorQuery(listing.cursor) });
}

function timelinePath(listing: TimelineListing): string {
  const path = `${runPath(listing)}/timeline`;
  return withQuery({ path, query: cursorQuery(listing.cursor) });
}

function incidentsPath(listing: IncidentsListing): string {
  const query = cursorQuery(listing.cursor);
  if (listing.state) {
    query.set('state', listing.state);
  }
  return withQuery({
    path: `${workspacePath(listing)}/incidents`,
    query,
  });
}

function resolutionPath(resolution: IncidentResolution): string {
  return `${runPath(resolution)}/incidents/${segment(resolution.incidentId)}/resolutions`;
}

/** O responsável como o `run` o recebe: "qualquer membro" vai sem `id`, e o papel e a pessoa, com ele. */
function assigneeBody(assignee: TaskAssignee | undefined): object | undefined {
  if (assignee === undefined) {
    return undefined;
  }
  return assignee.kind === 'anyone'
    ? { kind: 'anyone' }
    : { kind: assignee.kind, id: assignee.id };
}

function resolutionBody(resolution: IncidentResolution): object {
  const note = resolution.note?.trim() ?? '';
  return {
    kind: resolution.kind,
    exit: resolution.exit,
    values: resolution.values,
    assignee: assigneeBody(resolution.assignee),
    note: note === '' ? undefined : note,
    override: resolution.override,
  };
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
    ...createRunAdHocApi(client),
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
    listChildren: (listing) =>
      call({
        client,
        request: { method: 'GET', path: childrenPath(listing) },
        read: toRunPage,
      }),
    listTimeline: (listing) =>
      call({
        client,
        request: { method: 'GET', path: timelinePath(listing) },
        read: toTimelinePage,
      }),
    listBoardStarts: (board) =>
      call({
        client,
        request: {
          method: 'GET',
          path: `${boardPath(board)}/start-subscriptions`,
        },
        read: toBoardStarts,
      }),
    cancelRun: (intervention) =>
      intervene({ client, intervention, resource: 'cancellations' }),
    pauseRun: (intervention) =>
      intervene({ client, intervention, resource: 'pauses' }),
    resumeRun: (intervention) =>
      intervene({ client, intervention, resource: 'resumptions' }),
    sendSignal: (signal) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${runPath(signal)}/signals`,
          body: {
            activationId: signal.activationId,
            eventName: signal.eventName,
          },
          idempotencyKey: signal.idempotencyKey,
        },
        read: toSignalReceipt,
      }),
    sendMessage: (message) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${runPath(message)}/messages`,
          body: {
            activationId: message.activationId,
            messageName: message.messageName,
            values: message.values,
          },
          idempotencyKey: message.idempotencyKey,
        },
        read: toMessageReceipt,
      }),
    listIncidents: (listing) =>
      call({
        client,
        request: { method: 'GET', path: incidentsPath(listing) },
        read: toIncidentPage,
      }),
    resolveIncident: (resolution) =>
      call({
        client,
        request: {
          method: 'POST',
          path: resolutionPath(resolution),
          body: resolutionBody(resolution),
          idempotencyKey: resolution.idempotencyKey,
        },
        read: toResolutionReceipt,
      }),
  };
}
