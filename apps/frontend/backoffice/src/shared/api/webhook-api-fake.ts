import {
  type ApiErrorKind,
  type ApiFailure,
  type ApiResult,
  failed,
  succeeded,
} from './api-result';
import type { Page } from './board-contract';
import type { Problem } from './problem';
import type {
  DeliveryListing,
  DeliveryRedelivery,
  WebhookApi,
  WebhookChange,
  WebhookCreation,
  WebhookRemoval,
} from './webhook-api';
import type {
  WebhookCreated,
  WebhookData,
  WebhookDelivery,
} from './webhook-contract';
import type { WebhookErrorCode } from './webhook-errors';

/** Quando as inscrições do falso foram criadas e alteradas. */
export const FAKE_WEBHOOK_TIME = '2026-12-16T12:00:00.000Z';

type WebhookOperation = keyof WebhookApi;

/** O código e o status de uma falha que o falso devolve no lugar da resposta. */
export interface FakeWebhookFailure {
  /** Sem código, a falha é só o status, como um 500 sem corpo de problema. */
  readonly code?: WebhookErrorCode;
  readonly status: number;
}

/**
 * O serviço `integration` simulado só nos webhooks, em memória: revisão conferida no `If-Match`, o segredo sai só na
 * criação e a repetição com a mesma chave não o devolve, e as entregas são as que o teste põe.
 */
export interface FakeWebhookApi extends WebhookApi {
  /** As inscrições guardadas, na ordem em que entraram. */
  readonly webhooks: () => readonly WebhookData[];
  /** Os pedidos de criação recebidos, como chegaram. */
  readonly creations: readonly WebhookCreation[];
  /** Os pedidos de alteração recebidos, como chegaram. */
  readonly changes: readonly WebhookChange[];
  /** Os pedidos de remoção recebidos, como chegaram. */
  readonly removals: readonly WebhookRemoval[];
  /** Os reenvios recebidos, como chegaram. */
  readonly redeliveries: readonly DeliveryRedelivery[];
  /** O segredo que o falso entregou na criação de cada inscrição, para o teste conferir que a tela não o repete. */
  readonly secrets: () => ReadonlyMap<string, string>;
  /** Põe as entregas de uma inscrição, na ordem em que a tela as deve mostrar. */
  readonly setDeliveries: (
    webhookId: string,
    items: readonly WebhookDelivery[],
  ) => void;
  /** Põe as entregas em páginas; o cursor de cada página é o índice dela, como `"0"` e `"1"`. */
  readonly setDeliveryPages: (
    webhookId: string,
    pages: readonly (readonly WebhookDelivery[])[],
  ) => void;
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (
    operation: WebhookOperation,
    failure: FakeWebhookFailure,
  ) => void;
}

function problemOf({ code, status }: FakeWebhookFailure): Problem | undefined {
  return code === undefined ? undefined : { type: code, title: code, status };
}

/** Cria o falso com as inscrições que o teste precisa, em memória e de uso único por teste. */
export function createFakeWebhookApi(
  seed: readonly WebhookData[] = [],
): FakeWebhookApi {
  const store = new Map<string, WebhookData>(
    seed.map((item) => [item.id, item]),
  );
  const secrets = new Map<string, string>();
  const deliveries = new Map<string, WebhookDelivery[]>();
  const deliveryPages = new Map<string, WebhookDelivery[][]>();
  const failures = new Map<WebhookOperation, FakeWebhookFailure>();
  const creations: WebhookCreation[] = [];
  const changes: WebhookChange[] = [];
  const removals: WebhookRemoval[] = [];
  const redeliveries: DeliveryRedelivery[] = [];
  let sequence = 0;

  function queued(operation: WebhookOperation): ApiFailure | undefined {
    const failure = failures.get(operation);
    failures.delete(operation);
    return failure === undefined
      ? undefined
      : failed({
          kind: kindOf(failure.status),
          status: failure.status,
          problem: problemOf(failure),
        });
  }

  function kindOf(status: number): ApiErrorKind {
    if (status === 409 || status === 412) {
      return 'conflict';
    }
    if (status === 404) {
      return 'not-found';
    }
    if (status === 400 || status === 422) {
      return 'invalid';
    }
    return status >= 500 ? 'server' : 'unexpected';
  }

  function staleFailure(
    webhookId: string,
    revision: number,
  ): ApiFailure | undefined {
    const current = store.get(webhookId);
    if (current === undefined) {
      return failed({
        kind: 'not-found',
        status: 404,
        problem: { type: 'not_found', title: 'not_found', status: 404 },
      });
    }
    if (current.revision !== revision) {
      return failed({
        kind: 'conflict',
        status: 412,
        problem: {
          type: 'precondition_failed',
          title: 'precondition_failed',
          status: 412,
        },
      });
    }
    return undefined;
  }

  return {
    webhooks: () => [...store.values()],
    creations,
    changes,
    removals,
    redeliveries,
    secrets: () => secrets,

    setDeliveries: (webhookId, items) => {
      deliveries.set(webhookId, [...items]);
    },
    setDeliveryPages: (webhookId, pages) => {
      deliveryPages.set(
        webhookId,
        pages.map((page) => [...page]),
      );
    },
    failNext: (operation, failure) => {
      failures.set(operation, failure);
    },
    listWebhooks: async () => {
      const failure = queued('listWebhooks');
      if (failure) return failure;
      return succeeded([...store.values()]);
    },
    createWebhook: async (creation): Promise<ApiResult<WebhookCreated>> => {
      creations.push(creation);
      const failure = queued('createWebhook');
      if (failure) return failure;
      sequence += 1;
      const id = `wh-${sequence}`;
      const webhook: WebhookData = {
        id,
        name: creation.name,
        url: creation.url,
        events: [...creation.events],
        enabled: creation.enabled,
        removalPending: false,
        revision: 1,
        createdAt: FAKE_WEBHOOK_TIME,
        updatedAt: FAKE_WEBHOOK_TIME,
      };
      store.set(id, webhook);
      const secret = `whsec_fake_${sequence}`;
      secrets.set(id, secret);
      return succeeded({ webhook, secret });
    },
    changeWebhook: async (change): Promise<ApiResult<WebhookData>> => {
      changes.push(change);
      const failure =
        queued('changeWebhook') ??
        staleFailure(change.webhookId, change.revision);
      if (failure) return failure;
      const current = store.get(change.webhookId);
      if (current === undefined) {
        return failed({
          kind: 'not-found',
          status: 404,
          problem: { type: 'not_found', title: 'not_found', status: 404 },
        });
      }
      const updated: WebhookData = {
        ...current,
        name: change.name,
        url: change.url,
        events: [...change.events],
        enabled: change.enabled,
        revision: current.revision + 1,
        updatedAt: FAKE_WEBHOOK_TIME,
      };
      store.set(change.webhookId, updated);
      return succeeded(updated);
    },
    removeWebhook: async (removal): Promise<ApiResult<void>> => {
      removals.push(removal);
      const failure =
        queued('removeWebhook') ??
        staleFailure(removal.webhookId, removal.revision);
      if (failure) return failure;
      store.delete(removal.webhookId);
      return succeeded(undefined);
    },
    listDeliveries: async (
      listing: DeliveryListing,
    ): Promise<ApiResult<Page<WebhookDelivery>>> => {
      const failure = queued('listDeliveries');
      if (failure) return failure;
      const pages = deliveryPages.get(listing.webhookId) ?? [
        deliveries.get(listing.webhookId) ?? [],
      ];
      const index = Number(listing.cursor ?? 0);
      const next = index + 1;
      return succeeded({
        items: pages[index] ?? [],
        nextCursor: next < pages.length ? String(next) : null,
      });
    },
    redeliver: async (redelivery): Promise<ApiResult<void>> => {
      redeliveries.push(redelivery);
      const failure = queued('redeliver');
      if (failure) return failure;
      return succeeded(undefined);
    },
  };
}
