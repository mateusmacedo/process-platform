import { type ApiResult, failed, succeeded } from './api-result';
import type {
  AssistanceProvider,
  AssistanceSettings,
  SuggestionData,
  SuggestionRequest,
  SuggestionResolutionBody,
  SuggestionState,
} from './assistance-contract';
import {
  toCreatedId,
  toOpenIds,
  toSettingsBody,
  toSuggestion,
  toSuggestionState,
} from './assistance-contract-readers';
import {
  type Command,
  call,
  type InWorkspace,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient, HttpRequest } from './http-client';

export interface SettingsChange extends InWorkspace, Command {
  readonly enabled: boolean;
  readonly provider?: AssistanceProvider;
  readonly revision: number;
}

export interface SuggestionCreation extends InWorkspace, Command {
  readonly request: SuggestionRequest;
}

export interface OnSuggestion extends InWorkspace {
  readonly suggestionId: string;
}

export interface SuggestionReading extends OnSuggestion {
  /** Só as partes com `seq` maior que este. */
  readonly afterPart: number;
}

export interface SuggestionCommand extends OnSuggestion, Command {}

export interface ResolutionCommand extends SuggestionCommand {
  readonly body: SuggestionResolutionBody;
}

export interface OpenListing extends InWorkspace {
  readonly processId?: string;
}

/** A operação assistida do espaço, no serviço `assistance`, pelo BFF. */
export interface AssistanceApi {
  readonly readSettings: (
    on: InWorkspace,
  ) => Promise<ApiResult<AssistanceSettings>>;
  readonly changeSettings: (
    change: SettingsChange,
  ) => Promise<ApiResult<AssistanceSettings>>;
  /** `202`: o pedido entra na fila. */
  readonly requestSuggestion: (
    creation: SuggestionCreation,
  ) => Promise<ApiResult<{ readonly id: string }>>;
  readonly readSuggestion: (
    reading: SuggestionReading,
  ) => Promise<ApiResult<SuggestionData>>;
  /** Os ids dos pedidos ainda sem resposta que a pessoa alcança. */
  readonly listOpenSuggestions: (
    listing: OpenListing,
  ) => Promise<ApiResult<readonly string[]>>;
  readonly cancelSuggestion: (
    command: SuggestionCommand,
  ) => Promise<ApiResult<SuggestionState>>;
  readonly stopSuggestion: (
    command: SuggestionCommand,
  ) => Promise<ApiResult<SuggestionState>>;
  /** O desfecho que a pessoa deu à sugestão; `204`. */
  readonly resolveSuggestion: (
    command: ResolutionCommand,
  ) => Promise<ApiResult<void>>;
}

function assistancePath(on: InWorkspace): string {
  return `${workspacePath(on)}/assistance`;
}

function suggestionsPath(on: InWorkspace): string {
  return `${assistancePath(on)}/suggestions`;
}

function suggestionPath(on: OnSuggestion): string {
  return `${suggestionsPath(on)}/${segment(on.suggestionId)}`;
}

interface SettingsCall {
  readonly client: HttpClient;
  readonly request: HttpRequest;
}

// WHY: o `ETag` "0" da configuração nunca gravada é lido pelo cliente HTTP como sem revisão, e o `PUT` exige
// `If-Match` mesmo nela.
async function callSettings({
  client,
  request,
}: SettingsCall): Promise<ApiResult<AssistanceSettings>> {
  const result = await client.request(request);
  if (!result.ok) {
    return result;
  }
  const body = toSettingsBody(result.value.body);
  if (body === null) {
    return failed({ kind: 'unexpected', status: result.value.status });
  }
  return succeeded({ ...body, revision: result.value.revision ?? 0 });
}

function listingPath({ workspaceId, processId }: OpenListing): string {
  const query = new URLSearchParams({ state: 'open' });
  if (processId !== undefined) {
    query.set('processId', processId);
  }
  return withQuery({ path: suggestionsPath({ workspaceId }), query });
}

interface ResolutionCall {
  readonly client: HttpClient;
  readonly command: ResolutionCommand;
}

async function callResolution({
  client,
  command,
}: ResolutionCall): Promise<ApiResult<void>> {
  const result = await client.request({
    method: 'POST',
    path: `${suggestionPath(command)}/resolution`,
    body: command.body,
    idempotencyKey: command.idempotencyKey,
  });
  return result.ok ? succeeded(undefined) : result;
}

export function createAssistanceApi(client: HttpClient): AssistanceApi {
  const command = (verb: 'cancel' | 'stop', on: SuggestionCommand) =>
    call({
      client,
      request: {
        method: 'POST',
        path: `${suggestionPath(on)}/${verb}`,
        idempotencyKey: on.idempotencyKey,
      },
      read: toSuggestionState,
    });

  return {
    readSettings: (on) =>
      callSettings({
        client,
        request: { method: 'GET', path: `${assistancePath(on)}/settings` },
      }),
    changeSettings: (change) =>
      callSettings({
        client,
        request: {
          method: 'PUT',
          path: `${assistancePath(change)}/settings`,
          body: { enabled: change.enabled, provider: change.provider },
          idempotencyKey: change.idempotencyKey,
          ifMatch: change.revision,
        },
      }),
    requestSuggestion: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: suggestionsPath(creation),
          body: creation.request,
          idempotencyKey: creation.idempotencyKey,
        },
        read: toCreatedId,
      }),
    readSuggestion: (reading) =>
      call({
        client,
        request: {
          method: 'GET',
          path: `${suggestionPath(reading)}?afterPart=${reading.afterPart}`,
        },
        read: toSuggestion,
      }),
    listOpenSuggestions: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toOpenIds,
      }),
    cancelSuggestion: (on) => command('cancel', on),
    stopSuggestion: (on) => command('stop', on),
    resolveSuggestion: (resolution) =>
      callResolution({ client, command: resolution }),
  };
}
