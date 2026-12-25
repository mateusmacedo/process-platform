import { describe, expect, it, vi } from 'vitest';
import { type ApiResult, failed, succeeded } from './api-result';
import type { HttpClient, HttpRequest } from './http-client';
import { createWebhookApi } from './webhook-api';

const WEBHOOK_BODY = {
  id: 'wh-1',
  name: 'Pedidos',
  url: 'https://pedidos.exemplo.com/eventos',
  events: ['card.created.v1'],
  enabled: true,
  removalPending: false,
  revision: 4,
  createdAt: '2026-12-10T10:00:00.000Z',
  updatedAt: '2026-12-11T10:00:00.000Z',
};

interface Reply {
  readonly status: number;
  readonly body?: unknown;
}

/** Um cliente HTTP que guarda cada pedido e responde com o que o teste manda. */
function clientReplying(reply: Reply | ApiResult<never>) {
  const requests: HttpRequest[] = [];
  const request = vi.fn(async (req: HttpRequest) => {
    requests.push(req);
    if ('ok' in reply) {
      return reply;
    }
    return succeeded({
      status: reply.status,
      body: reply.body,
      revision: undefined,
    });
  });
  const client = { request, download: vi.fn() } as unknown as HttpClient;
  return { client, requests };
}

const FIELDS = {
  name: 'Pedidos',
  url: 'https://pedidos.exemplo.com/eventos',
  events: ['card.created.v1' as const],
  enabled: true,
};

describe('cliente das inscrições', () => {
  it('lista as inscrições do workspace no caminho do BFF', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: { items: [WEBHOOK_BODY] },
    });

    const result = await createWebhookApi(client).listWebhooks({
      workspaceId: 'ws-1',
    });

    expect(requests[0]).toMatchObject({
      method: 'GET',
      path: '/v1/workspaces/ws-1/webhooks',
    });
    expect(result.ok && result.value.map((webhook) => webhook.id)).toEqual([
      'wh-1',
    ]);
  });

  it('cria com a chave de idempotência e devolve o segredo da criação', async () => {
    const { client, requests } = clientReplying({
      status: 201,
      body: { ...WEBHOOK_BODY, secret: 'whsec_novo' },
    });

    const result = await createWebhookApi(client).createWebhook({
      workspaceId: 'ws-1',
      idempotencyKey: 'chave-1',
      ...FIELDS,
    });

    expect(requests[0]).toMatchObject({
      method: 'POST',
      path: '/v1/workspaces/ws-1/webhooks',
      idempotencyKey: 'chave-1',
      body: FIELDS,
    });
    expect(result.ok && result.value.secret).toBe('whsec_novo');
  });

  it('altera com a revisão lida no If-Match e o corpo completo', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: WEBHOOK_BODY,
    });

    const result = await createWebhookApi(client).changeWebhook({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      revision: 3,
      idempotencyKey: 'chave-2',
      ...FIELDS,
    });

    expect(requests[0]).toMatchObject({
      method: 'PATCH',
      path: '/v1/workspaces/ws-1/webhooks/wh-1',
      ifMatch: 3,
      idempotencyKey: 'chave-2',
      body: FIELDS,
    });
    expect(result.ok && result.value.revision).toBe(4);
  });

  it('remove com a revisão no If-Match e não lê corpo', async () => {
    const { client, requests } = clientReplying({ status: 204 });

    const result = await createWebhookApi(client).removeWebhook({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      revision: 4,
      idempotencyKey: 'chave-3',
    });

    expect(requests[0]).toMatchObject({
      method: 'DELETE',
      ifMatch: 4,
      idempotencyKey: 'chave-3',
    });
    expect(result.ok).toBe(true);
  });

  it('lê uma página de entregas com o cursor na consulta', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: { items: [], nextCursor: 'c-2' },
    });

    const result = await createWebhookApi(client).listDeliveries({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      cursor: 'c-1',
    });

    expect(requests[0]?.path).toBe(
      '/v1/workspaces/ws-1/webhooks/wh-1/deliveries?cursor=c-1',
    );
    expect(result.ok && result.value.nextCursor).toBe('c-2');
  });

  it('reenvia com a chave da tentativa e sem corpo', async () => {
    const { client, requests } = clientReplying({ status: 202 });

    const result = await createWebhookApi(client).redeliver({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      deliveryId: 'd-1',
      idempotencyKey: 'chave-4',
    });

    expect(requests[0]).toMatchObject({
      method: 'POST',
      path: '/v1/workspaces/ws-1/webhooks/wh-1/deliveries/d-1/redeliveries',
      idempotencyKey: 'chave-4',
    });
    expect(result.ok).toBe(true);
  });

  it('devolve a falha do HTTP sem ler o corpo', async () => {
    const error = failed({ kind: 'conflict', status: 412 }).error;
    const { client } = clientReplying({ ok: false, error } as ApiResult<never>);

    const result = await createWebhookApi(client).changeWebhook({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      revision: 1,
      idempotencyKey: 'chave-5',
      ...FIELDS,
    });

    expect(result).toEqual({ ok: false, error });
  });

  it('trata um corpo fora do contrato como falha inesperada', async () => {
    const { client } = clientReplying({ status: 200, body: { itens: [] } });

    const result = await createWebhookApi(client).listWebhooks({
      workspaceId: 'ws-1',
    });

    expect(result.ok).toBe(false);
    expect(!result.ok && result.error.kind).toBe('unexpected');
  });

  it('lista as entregas sem cursor quando é a primeira página', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: { items: [] },
    });

    await createWebhookApi(client).listDeliveries({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
    });

    expect(requests[0]?.path).toBe(
      '/v1/workspaces/ws-1/webhooks/wh-1/deliveries',
    );
  });
});
