import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import {
  call,
  type InWorkspace,
  nothing,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { ConnectionData, ConnectionType } from './connection-contract';
import { toConnection, toConnectionPage } from './connection-contract-readers';
import type { HttpClient } from './http-client';

export interface ConnectionsListing extends InWorkspace {
  /** O cursor da página seguinte; sem ele, a primeira. */
  readonly cursor?: string;
}

/** Uma conexão do espaço, pelo id. */
export interface OnConnection extends InWorkspace {
  readonly connectionId: string;
}

/**
 * Uma conexão nova; os cabeçalhos e o segredo só valem em `http`, os domínios dos destinatários só em `email`, e o que
 * ficar de fora não é enviado.
 */
export interface ConnectionCreation extends InWorkspace {
  readonly name: string;
  readonly type: ConnectionType;
  readonly destination: string;
  readonly capacity: number;
  readonly ratePerMinute: number;
  /** Só `email`; vazia aceita qualquer destinatário. */
  readonly allowedRecipientDomains?: readonly string[];
  readonly idempotencyHeader?: string;
  readonly authHeader?: string;
  /** Só de escrita: o serviço o guarda no Secrets Manager e nunca o devolve. */
  readonly secret?: string;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/**
 * A alteração de uma conexão, com a revisão lida em `revision` (vai no `If-Match`). O tipo não muda. Campo fora do
 * pedido continua como está; texto vazio em um cabeçalho o limpa, e um `secret` ausente mantém o segredo atual. O
 * segredo e o cabeçalho dele andam juntos: para tirar os dois, `authHeader: ''` e `secret: ''`. Trocar o esquema, o
 * servidor ou a porta do destino de uma conexão com segredo exige um `secret` novo ou tirar o segredo; o serviço recusa
 * com `400 invalid_input` e o campo `secret` em `fields`. Em `allowedRecipientDomains`, ausente mantém a lista e uma
 * lista vazia a esvazia.
 */
export interface ConnectionChange extends OnConnection {
  readonly revision: number;
  readonly name: string;
  readonly destination: string;
  readonly capacity: number;
  readonly ratePerMinute: number;
  readonly allowedRecipientDomains?: readonly string[];
  readonly idempotencyHeader?: string;
  readonly authHeader?: string;
  readonly secret?: string;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/** A remoção de uma conexão, com a revisão lida em `revision` (vai no `If-Match`). */
export interface ConnectionRemoval extends OnConnection {
  readonly revision: number;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/** As conexões do espaço de trabalho no serviço `process`, pelo BFF. */
export interface ConnectionApi {
  readonly listConnections: (
    listing: ConnectionsListing,
  ) => Promise<ApiResult<Page<ConnectionData>>>;
  readonly createConnection: (
    creation: ConnectionCreation,
  ) => Promise<ApiResult<ConnectionData>>;
  readonly changeConnection: (
    change: ConnectionChange,
  ) => Promise<ApiResult<ConnectionData>>;
  /** `409 connection_in_use` quando uma versão publicada de um processo ainda usa a conexão. */
  readonly removeConnection: (
    removal: ConnectionRemoval,
  ) => Promise<ApiResult<void>>;
}

function connectionsPath(on: InWorkspace): string {
  return `${workspacePath(on)}/connections`;
}

function connectionPath(on: OnConnection): string {
  return `${connectionsPath(on)}/${segment(on.connectionId)}`;
}

function listingPath({ workspaceId, cursor }: ConnectionsListing): string {
  const query = new URLSearchParams();
  if (cursor !== undefined) {
    query.set('cursor', cursor);
  }
  return withQuery({ path: connectionsPath({ workspaceId }), query });
}

function creationBody(creation: ConnectionCreation): object {
  return {
    name: creation.name,
    type: creation.type,
    destination: creation.destination,
    capacity: creation.capacity,
    ratePerMinute: creation.ratePerMinute,
    ...(creation.allowedRecipientDomains === undefined
      ? {}
      : { allowedRecipientDomains: creation.allowedRecipientDomains }),
    ...(creation.idempotencyHeader === undefined
      ? {}
      : { idempotencyHeader: creation.idempotencyHeader }),
    ...(creation.authHeader === undefined
      ? {}
      : { authHeader: creation.authHeader }),
    ...(creation.secret === undefined ? {} : { secret: creation.secret }),
  };
}

function changeBody(change: ConnectionChange): object {
  return {
    name: change.name,
    destination: change.destination,
    capacity: change.capacity,
    ratePerMinute: change.ratePerMinute,
    ...(change.allowedRecipientDomains === undefined
      ? {}
      : { allowedRecipientDomains: change.allowedRecipientDomains }),
    ...(change.idempotencyHeader === undefined
      ? {}
      : { idempotencyHeader: change.idempotencyHeader }),
    ...(change.authHeader === undefined
      ? {}
      : { authHeader: change.authHeader }),
    ...(change.secret === undefined ? {} : { secret: change.secret }),
  };
}

/** O cliente das conexões sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createConnectionApi(client: HttpClient): ConnectionApi {
  return {
    listConnections: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toConnectionPage,
      }),
    createConnection: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: connectionsPath(creation),
          body: creationBody(creation),
          idempotencyKey: creation.idempotencyKey,
        },
        read: toConnection,
      }),
    changeConnection: (change) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: connectionPath(change),
          body: changeBody(change),
          ifMatch: change.revision,
          idempotencyKey: change.idempotencyKey,
        },
        read: toConnection,
      }),
    removeConnection: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: connectionPath(removal),
          ifMatch: removal.revision,
          idempotencyKey: removal.idempotencyKey,
        },
        read: nothing,
      }),
  };
}
