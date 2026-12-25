import { describe, expect, it } from 'vitest';
import { createFakeWebhookApi, FAKE_WEBHOOK_TIME } from './webhook-api-fake';
import type { WebhookData } from './webhook-contract';

const WEBHOOK: WebhookData = {
  id: 'wh-1',
  name: 'Pedidos',
  url: 'https://pedidos.exemplo.com/eventos',
  events: ['card.created.v1'],
  enabled: true,
  removalPending: false,
  revision: 2,
  createdAt: FAKE_WEBHOOK_TIME,
  updatedAt: FAKE_WEBHOOK_TIME,
};

const CHANGE = {
  workspaceId: 'ws-1',
  webhookId: 'wh-1',
  idempotencyKey: 'k-1',
  revision: 2,
  name: 'Pedidos',
  url: WEBHOOK.url,
  events: ['card.created.v1' as const],
  enabled: false,
};

describe('falso dos webhooks', () => {
  it('cria com segredo e guarda a inscrição com a revisão inicial', async () => {
    const api = createFakeWebhookApi([]);

    const result = await api.createWebhook({
      workspaceId: 'ws-1',
      idempotencyKey: 'k-0',
      name: 'Faturas',
      url: 'https://faturas.exemplo.com',
      events: ['task.decided.v1'],
      enabled: true,
    });

    expect(result.ok && result.value.secret).toBe('whsec_fake_1');
    expect(api.secrets().get('wh-1')).toBe('whsec_fake_1');
    expect(api.webhooks()).toHaveLength(1);
    expect(api.webhooks()[0]?.revision).toBe(1);
  });

  it('recusa a alteração de uma inscrição que não existe, com 404', async () => {
    const api = createFakeWebhookApi([]);

    const result = await api.changeWebhook(CHANGE);

    expect(!result.ok && result.error.kind).toBe('not-found');
    expect(!result.ok && result.error.status).toBe(404);
  });

  it('recusa a alteração com revisão velha, com 412, e aceita a revisão atual', async () => {
    const api = createFakeWebhookApi([WEBHOOK]);

    const stale = await api.changeWebhook({ ...CHANGE, revision: 1 });
    const current = await api.changeWebhook({ ...CHANGE, revision: 2 });

    expect(!stale.ok && stale.error.status).toBe(412);
    expect(current.ok && current.value.revision).toBe(3);
    expect(current.ok && current.value.enabled).toBe(false);
  });

  it('remove a inscrição com a revisão atual e recusa a que não existe', async () => {
    const api = createFakeWebhookApi([WEBHOOK]);

    const missing = await api.removeWebhook({
      workspaceId: 'ws-1',
      webhookId: 'nao-existe',
      revision: 1,
      idempotencyKey: 'k',
    });
    const removed = await api.removeWebhook({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      revision: 2,
      idempotencyKey: 'k',
    });

    expect(!missing.ok && missing.error.status).toBe(404);
    expect(removed.ok).toBe(true);
    expect(api.webhooks()).toHaveLength(0);
  });

  it('entrega as entregas que o teste põe e o reenvio fica registrado', async () => {
    const api = createFakeWebhookApi([WEBHOOK]);
    api.setDeliveries('wh-1', []);

    const listed = await api.listDeliveries({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
    });
    const redelivered = await api.redeliver({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      deliveryId: 'd-1',
      idempotencyKey: 'k',
    });

    expect(listed.ok && listed.value.items).toEqual([]);
    expect(redelivered.ok).toBe(true);
    expect(api.redeliveries).toHaveLength(1);
  });

  it('mapeia o status da falha injetada para o tipo de erro do cliente', async () => {
    const api = createFakeWebhookApi([WEBHOOK]);
    const statuses: [number, string][] = [
      [409, 'conflict'],
      [404, 'not-found'],
      [400, 'invalid'],
      [500, 'server'],
      [418, 'unexpected'],
    ];

    for (const [status, kind] of statuses) {
      api.failNext('listWebhooks', { status });
      const result = await api.listWebhooks({ workspaceId: 'ws-1' });
      expect(!result.ok && result.error.kind).toBe(kind);
    }
  });

  it('devolve a falha com o código do problema quando a injeção traz um', async () => {
    const api = createFakeWebhookApi([WEBHOOK]);

    api.failNext('removeWebhook', {
      code: 'webhook_removal_pending',
      status: 409,
    });
    const result = await api.removeWebhook({
      workspaceId: 'ws-1',
      webhookId: 'wh-1',
      revision: 2,
      idempotencyKey: 'k',
    });

    expect(!result.ok && result.error.problem?.type).toBe(
      'webhook_removal_pending',
    );
  });
});
