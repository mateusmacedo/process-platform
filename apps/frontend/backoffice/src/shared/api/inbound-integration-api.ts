import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import {
  type Command,
  call,
  commandHeaders,
  type InWorkspace,
  nothing,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient, HttpRequest } from './http-client';
import type {
  InboundCreated,
  InboundIntegrationData,
  InboundKind,
  InboundReception,
  InboundTarget,
} from './inbound-integration-contract';
import {
  toInbound,
  toInboundCreated,
  toInboundList,
  toReceptionPage,
} from './inbound-integration-contract-readers';

/** Os campos que a criação leva; o alvo só existe em `CREATE_CARD`. */
export interface InboundCreationFields {
  readonly name: string;
  readonly kind: InboundKind;
  readonly target: InboundTarget | null;
  readonly enabled: boolean;
}

/** A alteração aceita só o nome e a ligada: tipo e alvo são imutáveis no contrato. */
export interface InboundChangeFields {
  readonly name: string;
  readonly enabled: boolean;
}

/** Uma integração nova; a chave de idempotência é a da intenção, repetida em cada nova tentativa do mesmo pedido. */
export interface InboundCreation
  extends InWorkspace,
    Command,
    InboundCreationFields {}

/** A alteração, com a revisão lida em `revision` (vai no `If-Match`). */
export interface InboundChange
  extends OnInboundIntegration,
    Command,
    InboundChangeFields {
  readonly revision: number;
}

/** A revogação, com a revisão lida em `revision` (vai no `If-Match`). */
export interface InboundRevocation extends OnInboundIntegration, Command {
  readonly revision: number;
}

export interface OnInboundIntegration extends InWorkspace {
  readonly integrationId: string;
}

export interface InboundReceptionListing extends OnInboundIntegration {
  readonly cursor?: string;
}

/** As integrações de entrada do espaço, no serviço `integration`, pelo BFF. */
export interface InboundIntegrationApi {
  readonly listIntegrations: (
    on: InWorkspace,
  ) => Promise<ApiResult<readonly InboundIntegrationData[]>>;
  readonly createIntegration: (
    creation: InboundCreation,
  ) => Promise<ApiResult<InboundCreated>>;
  readonly changeIntegration: (
    change: InboundChange,
  ) => Promise<ApiResult<InboundIntegrationData>>;
  /** `204`: a revogação é idempotente; uma repetição depois de terminada não falha. */
  readonly revokeIntegration: (
    revocation: InboundRevocation,
  ) => Promise<ApiResult<void>>;
  readonly listReceptions: (
    listing: InboundReceptionListing,
  ) => Promise<ApiResult<Page<InboundReception>>>;
}

function integrationsPath(on: InWorkspace): string {
  return `${workspacePath(on)}/inbound-integrations`;
}

function integrationPath(on: OnInboundIntegration): string {
  return `${integrationsPath(on)}/${segment(on.integrationId)}`;
}

/** Só `CREATE_CARD` leva alvo: nos outros tipos o contrato o proíbe, e mandá-lo recusaria a criação. */
function creationBody(fields: InboundCreationFields): object {
  const base = {
    name: fields.name,
    kind: fields.kind,
    enabled: fields.enabled,
  };
  if (fields.kind !== 'CREATE_CARD' || fields.target === null) {
    return base;
  }
  return { ...base, target: fields.target };
}

function changeBody(fields: InboundChangeFields): object {
  return { name: fields.name, enabled: fields.enabled };
}

function receptionsPath({ cursor, ...on }: InboundReceptionListing): string {
  const query = new URLSearchParams();
  if (cursor !== undefined) {
    query.set('cursor', cursor);
  }
  return withQuery({
    path: `${integrationPath(on)}/receptions`,
    query,
  });
}

/** O cliente das integrações de entrada sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createInboundIntegrationApi(
  client: HttpClient,
): InboundIntegrationApi {
  return {
    listIntegrations: (on) =>
      call({
        client,
        request: { method: 'GET', path: integrationsPath(on) },
        read: toInboundList,
      }),
    createIntegration: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: integrationsPath(creation),
          body: creationBody(creation),
          ...commandHeaders(creation),
        },
        read: toInboundCreated,
      }),
    changeIntegration: (change) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: integrationPath(change),
          body: changeBody(change),
          ...commandHeaders(change),
          ifMatch: change.revision,
        },
        read: toInbound,
      }),
    revokeIntegration: (revocation) =>
      call({
        client,
        request: revocationRequest(revocation),
        read: nothing,
      }),
    listReceptions: (listing) =>
      call({
        client,
        request: { method: 'GET', path: receptionsPath(listing) },
        read: toReceptionPage,
      }),
  };
}

function revocationRequest(revocation: InboundRevocation): HttpRequest {
  return {
    method: 'DELETE',
    path: integrationPath(revocation),
    ...commandHeaders(revocation),
    ifMatch: revocation.revision,
  };
}
