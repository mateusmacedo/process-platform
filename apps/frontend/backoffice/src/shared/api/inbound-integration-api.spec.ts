import { describe, expect, it, vi } from 'vitest';
import { type ApiResult, failed, succeeded } from './api-result';
import type { HttpClient, HttpRequest } from './http-client';
import { createInboundIntegrationApi } from './inbound-integration-api';

const CARD_BODY = {
  id: 'in-1',
  name: 'Pedidos do site',
  kind: 'CREATE_CARD',
  target: { boardId: 'board-1', columnId: 'col-1' },
  enabled: true,
  removalPending: false,
  clientId: 'client-in-1',
  scope: 'inbound/in-1',
  eventsPath: '/v1/inbound/in-1/events',
  revision: 2,
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-11T10:00:00Z',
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

describe('cliente das integrações de entrada', () => {
  it('lista no caminho das integrações do workspace', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: { items: [CARD_BODY] },
    });
    const result = await createInboundIntegrationApi(client).listIntegrations({
      workspaceId: 'ws-1',
    });
    expect(requests[0]).toMatchObject({
      method: 'GET',
      path: '/v1/workspaces/ws-1/inbound-integrations',
    });
    expect(result.ok && result.value).toHaveLength(1);
  });

  it('cria cartão com o alvo e a chave de idempotência', async () => {
    const { client, requests } = clientReplying({
      status: 201,
      body: CARD_BODY,
    });
    await createInboundIntegrationApi(client).createIntegration({
      workspaceId: 'ws-1',
      idempotencyKey: 'chave-1',
      name: 'Pedidos do site',
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'col-1' },
      enabled: true,
    });
    expect(requests[0]).toMatchObject({
      method: 'POST',
      path: '/v1/workspaces/ws-1/inbound-integrations',
      idempotencyKey: 'chave-1',
      body: {
        name: 'Pedidos do site',
        kind: 'CREATE_CARD',
        target: { boardId: 'board-1', columnId: 'col-1' },
        enabled: true,
      },
    });
  });

  it('cria sinal de execução sem mandar alvo', async () => {
    const { client, requests } = clientReplying({
      status: 201,
      body: { ...CARD_BODY, kind: 'SIGNAL_RUN', target: undefined },
    });
    await createInboundIntegrationApi(client).createIntegration({
      workspaceId: 'ws-1',
      idempotencyKey: 'chave-2',
      name: 'Aprovação',
      kind: 'SIGNAL_RUN',
      target: null,
      enabled: false,
    });
    expect(requests[0]?.body).toEqual({
      name: 'Aprovação',
      kind: 'SIGNAL_RUN',
      enabled: false,
    });
  });

  it('a criação lê o segredo da resposta', async () => {
    const { client } = clientReplying({
      status: 201,
      body: { ...CARD_BODY, clientSecret: 'segredo', tokenUrl: 'https://t' },
    });
    const result = await createInboundIntegrationApi(client).createIntegration({
      workspaceId: 'ws-1',
      idempotencyKey: 'chave-3',
      name: 'Pedidos do site',
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'col-1' },
      enabled: true,
    });
    expect(result.ok && result.value.clientSecret).toBe('segredo');
  });

  it('altera só nome e ligada, com If-Match e chave de idempotência', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: CARD_BODY,
    });
    await createInboundIntegrationApi(client).changeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 2,
      idempotencyKey: 'chave-4',
      name: 'Pedidos do site',
      enabled: false,
    });
    expect(requests[0]).toMatchObject({
      method: 'PATCH',
      path: '/v1/workspaces/ws-1/inbound-integrations/in-1',
      ifMatch: 2,
      idempotencyKey: 'chave-4',
      body: { name: 'Pedidos do site', enabled: false },
    });
  });

  it('revoga com DELETE, If-Match e chave de idempotência', async () => {
    const { client, requests } = clientReplying({ status: 204 });
    const result = await createInboundIntegrationApi(client).revokeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 2,
      idempotencyKey: 'chave-5',
    });
    expect(requests[0]).toMatchObject({
      method: 'DELETE',
      path: '/v1/workspaces/ws-1/inbound-integrations/in-1',
      ifMatch: 2,
      idempotencyKey: 'chave-5',
    });
    expect(result.ok).toBe(true);
  });

  it('lê as recepções com o cursor na consulta', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: {
        items: [
          {
            receivedAt: '2026-12-12T09:00:00Z',
            senderKey: 'erp',
            outcome: 'ACCEPTED',
            reason: null,
            kind: 'CREATE_CARD',
            summary: null,
          },
        ],
        nextCursor: '1',
      },
    });
    const result = await createInboundIntegrationApi(client).listReceptions({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      cursor: '1',
    });
    expect(requests[0]).toMatchObject({
      method: 'GET',
      path: '/v1/workspaces/ws-1/inbound-integrations/in-1/receptions?cursor=1',
    });
    expect(result.ok && result.value.nextCursor).toBe('1');
  });

  it('as recepções sem cursor vão sem consulta', async () => {
    const { client, requests } = clientReplying({
      status: 200,
      body: { items: [], nextCursor: null },
    });
    await createInboundIntegrationApi(client).listReceptions({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
    });
    expect(requests[0]?.path).toBe(
      '/v1/workspaces/ws-1/inbound-integrations/in-1/receptions',
    );
  });

  it('devolve a falha do cliente sem tratar', async () => {
    const error = { kind: 'conflict', status: 412, message: 'x' } as const;
    const { client } = clientReplying(failed(error));
    const result = await createInboundIntegrationApi(client).changeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 1,
      idempotencyKey: 'chave-6',
      name: 'x',
      enabled: true,
    });
    expect(result.ok).toBe(false);
  });
});
