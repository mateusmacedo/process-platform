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
  WebhookCreated,
  WebhookData,
  WebhookDelivery,
  WebhookEventType,
} from './webhook-contract';
import {
  toDeliveryPage,
  toWebhook,
  toWebhookCreated,
  toWebhookList,
} from './webhook-contract-readers';

/** Os campos de uma inscrição, como o pedido de criar e o de alterar os levam. */
export interface WebhookFields {
  readonly name: string;
  readonly url: string;
  readonly events: readonly WebhookEventType[];
  readonly enabled: boolean;
}

/** Uma inscrição nova; a chave de idempotência é a da intenção, repetida em cada nova tentativa do mesmo pedido. */
export interface WebhookCreation extends InWorkspace, Command, WebhookFields {}

/**
 * A alteração de uma inscrição, com a revisão lida em `revision` (vai no `If-Match`). O pedido leva os quatro campos,
 * porque o contrato os exige todos.
 */
export interface WebhookChange extends OnWebhook, Command, WebhookFields {
  readonly revision: number;
}

/** A remoção de uma inscrição, com a revisão lida em `revision` (vai no `If-Match`). */
export interface WebhookRemoval extends OnWebhook, Command {
  readonly revision: number;
}

export interface OnWebhook extends InWorkspace {
  readonly webhookId: string;
}

export interface OnDelivery extends OnWebhook {
  readonly deliveryId: string;
}

export interface DeliveryListing extends OnWebhook {
  readonly cursor?: string;
}

/** O pedido de reenvio de uma entrega; a chave é da tentativa de reenviar, repetida se a pessoa tentar de novo. */
export interface DeliveryRedelivery extends OnDelivery, Command {}

/** As inscrições de webhook de saída do espaço, no serviço `integration`, pelo BFF. */
export interface WebhookApi {
  readonly listWebhooks: (
    on: InWorkspace,
  ) => Promise<ApiResult<readonly WebhookData[]>>;
  readonly createWebhook: (
    creation: WebhookCreation,
  ) => Promise<ApiResult<WebhookCreated>>;
  readonly changeWebhook: (
    change: WebhookChange,
  ) => Promise<ApiResult<WebhookData>>;
  readonly removeWebhook: (removal: WebhookRemoval) => Promise<ApiResult<void>>;
  readonly listDeliveries: (
    listing: DeliveryListing,
  ) => Promise<ApiResult<Page<WebhookDelivery>>>;
  /** `202`: a tentativa fica agendada para já, com o mesmo id de evento. */
  readonly redeliver: (
    redelivery: DeliveryRedelivery,
  ) => Promise<ApiResult<void>>;
}

function webhooksPath(on: InWorkspace): string {
  return `${workspacePath(on)}/webhooks`;
}

function webhookPath(on: OnWebhook): string {
  return `${webhooksPath(on)}/${segment(on.webhookId)}`;
}

function deliveriesPath(on: OnWebhook): string {
  return `${webhookPath(on)}/deliveries`;
}

function fieldsBody(fields: WebhookFields): object {
  return {
    name: fields.name,
    url: fields.url,
    events: [...fields.events],
    enabled: fields.enabled,
  };
}

function listingPath({ webhookId, workspaceId, cursor }: DeliveryListing) {
  const query = new URLSearchParams();
  if (cursor !== undefined) {
    query.set('cursor', cursor);
  }
  return withQuery({
    path: deliveriesPath({ workspaceId, webhookId }),
    query,
  });
}

/** O cliente das inscrições sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createWebhookApi(client: HttpClient): WebhookApi {
  return {
    listWebhooks: (on) =>
      call({
        client,
        request: { method: 'GET', path: webhooksPath(on) },
        read: (body) => toWebhookList(body),
      }),
    createWebhook: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: webhooksPath(creation),
          body: fieldsBody(creation),
          ...commandHeaders(creation),
        },
        read: toWebhookCreated,
      }),
    changeWebhook: (change) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: webhookPath(change),
          body: fieldsBody(change),
          ...commandHeaders(change),
          ifMatch: change.revision,
        },
        read: toWebhook,
      }),
    removeWebhook: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: webhookPath(removal),
          ...commandHeaders(removal),
          ifMatch: removal.revision,
        },
        read: nothing,
      }),
    listDeliveries: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toDeliveryPage,
      }),
    redeliver: (redelivery) =>
      call({
        client,
        request: redeliveryRequest(redelivery),
        read: nothing,
      }),
  };
}

function redeliveryRequest(redelivery: DeliveryRedelivery): HttpRequest {
  return {
    method: 'POST',
    path: `${deliveriesPath(redelivery)}/${segment(redelivery.deliveryId)}/redeliveries`,
    idempotencyKey: redelivery.idempotencyKey,
  };
}
