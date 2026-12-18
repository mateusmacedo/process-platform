import { describe, expect, it } from 'vitest';
import { createFakeInboundApi } from './inbound-integration-api-fake';
import type { InboundIntegrationData } from './inbound-integration-contract';
import { INBOUND_INTEGRATION_LIMIT } from './inbound-integration-errors';

const CARD: InboundIntegrationData = {
  id: 'in-1',
  name: 'Pedidos',
  kind: 'CREATE_CARD',
  target: { boardId: 'board-1', columnId: 'col-1' },
  enabled: true,
  removalPending: false,
  clientId: 'client-in-1',
  scope: 'inbound/in-1',
  eventsPath: '/v1/inbound/in-1/events',
  revision: 1,
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-10T10:00:00Z',
};

const CREATION = {
  workspaceId: 'ws-1',
  idempotencyKey: 'k-1',
  name: 'Novo',
  kind: 'CREATE_CARD' as const,
  target: { boardId: 'board-1', columnId: 'col-1' },
  enabled: true,
};

describe('falso das integrações de entrada', () => {
  it('a criação devolve o segredo uma vez, guardado por id', async () => {
    const fake = createFakeInboundApi();
    const result = await fake.createIntegration(CREATION);
    expect(result.ok && result.value.clientSecret).toMatch(/^inbound-secret-/);
    expect(fake.secrets().size).toBe(1);
  });

  it('recusa a criação além do limite', async () => {
    const seed = Array.from(
      { length: INBOUND_INTEGRATION_LIMIT },
      (_, index) => ({
        ...CARD,
        id: `in-${index}`,
      }),
    );
    const fake = createFakeInboundApi(seed);
    const result = await fake.createIntegration(CREATION);
    expect(result.ok).toBe(false);
  });

  it('a alteração com revisão velha recusa com 412', async () => {
    const fake = createFakeInboundApi([CARD]);
    const result = await fake.changeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 9,
      idempotencyKey: 'k-2',
      name: 'Pedidos',
      enabled: false,
    });
    expect(!result.ok && result.error.status).toBe(412);
  });

  it('a alteração aceita a revisão atual e sobe a revisão', async () => {
    const fake = createFakeInboundApi([CARD]);
    const result = await fake.changeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 1,
      idempotencyKey: 'k-3',
      name: 'Pedidos',
      enabled: false,
    });
    expect(result.ok && result.value).toMatchObject({
      enabled: false,
      revision: 2,
    });
  });

  it('não altera uma integração em revogação', async () => {
    const fake = createFakeInboundApi([{ ...CARD, removalPending: true }]);
    const result = await fake.changeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 1,
      idempotencyKey: 'k-4',
      name: 'Pedidos',
      enabled: false,
    });
    expect(!result.ok && result.error.status).toBe(409);
  });

  it('a revogação tira a integração e recusa a que não existe', async () => {
    const fake = createFakeInboundApi([CARD]);
    const removed = await fake.revokeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 1,
      idempotencyKey: 'k-5',
    });
    expect(removed.ok).toBe(true);
    expect(fake.integrations()).toHaveLength(0);
    const missing = await fake.revokeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 1,
      idempotencyKey: 'k-6',
    });
    expect(!missing.ok && missing.error.status).toBe(404);
  });

  it('pagina as recepções pelo cursor e acaba com nulo', async () => {
    const fake = createFakeInboundApi([CARD]);
    const reception = {
      receivedAt: '2026-12-12T09:00:00Z',
      senderKey: 'erp',
      outcome: 'ACCEPTED' as const,
      reason: null,
      kind: 'CREATE_CARD',
      summary: null,
    };
    fake.setReceptionPages('in-1', [[reception], [reception]]);
    const first = await fake.listReceptions({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
    });
    expect(first.ok && first.value.nextCursor).toBe('1');
    const second = await fake.listReceptions({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      cursor: '1',
    });
    expect(second.ok && second.value.nextCursor).toBeNull();
  });

  it('a falha preparada vale uma vez só', async () => {
    const fake = createFakeInboundApi([CARD]);
    fake.failNext('listIntegrations', { status: 500 });
    expect((await fake.listIntegrations({ workspaceId: 'ws-1' })).ok).toBe(
      false,
    );
    expect((await fake.listIntegrations({ workspaceId: 'ws-1' })).ok).toBe(
      true,
    );
  });

  it('a alteração de uma integração que não existe devolve 404', async () => {
    const fake = createFakeInboundApi();
    const result = await fake.changeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'nada',
      revision: 1,
      idempotencyKey: 'k-7',
      name: 'x',
      enabled: true,
    });
    expect(!result.ok && result.error.status).toBe(404);
  });

  it('a falha preparada vale para cada operação e traz o código de problema', async () => {
    const fake = createFakeInboundApi([CARD]);
    fake.failNext('createIntegration', {
      status: 422,
      code: 'inbound_integration_invalid',
      fields: [{ name: 'name', message: 'curto' }],
    });
    const created = await fake.createIntegration(CREATION);
    expect(!created.ok && created.error.problem?.type).toBe(
      'inbound_integration_invalid',
    );
    fake.failNext('listReceptions', { status: 503 });
    const receptions = await fake.listReceptions({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
    });
    expect(!receptions.ok && receptions.error.kind).toBe('server');
    fake.failNext('revokeIntegration', { status: 400 });
    const revoked = await fake.revokeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 1,
      idempotencyKey: 'k-8',
    });
    expect(!revoked.ok && revoked.error.kind).toBe('invalid');
    fake.failNext('changeIntegration', { status: 418 });
    const changed = await fake.changeIntegration({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
      revision: 1,
      idempotencyKey: 'k-9',
      name: 'x',
      enabled: true,
    });
    expect(!changed.ok && changed.error.kind).toBe('unexpected');
  });

  it('a lista de recepções sem páginas preparadas vem vazia e sem cursor', async () => {
    const fake = createFakeInboundApi([CARD]);
    const result = await fake.listReceptions({
      workspaceId: 'ws-1',
      integrationId: 'in-1',
    });
    expect(result.ok && result.value).toEqual({ items: [], nextCursor: null });
  });
});
