import { apiResponse, clientAnswering } from './api-test-kit';
import { createConnectionApi } from './connection-api';
import { connectionErrorMessage } from './connection-errors';

const WORKSPACE = { workspaceId: 'ws 1' };
const WRITING = { ...WORKSPACE, idempotencyKey: 'k-1' };

const CONNECTION_BODY = {
  connectionId: 'conn-1',
  workspaceId: 'ws 1',
  name: 'API de pedidos',
  type: 'http',
  destination: 'https://api.exemplo.com',
  capacity: 5,
  ratePerMinute: 60,
  allowedRecipientDomains: [],
  idempotencyHeader: 'Idempotency-Key',
  secretConfigured: true,
  createdAt: '2026-12-13T12:00:00Z',
  updatedAt: '2026-12-13T12:00:00Z',
  revision: 2,
};

const CONNECTION_READ = {
  connectionId: 'conn-1',
  workspaceId: 'ws 1',
  name: 'API de pedidos',
  type: 'http',
  destination: 'https://api.exemplo.com',
  capacity: 5,
  ratePerMinute: 60,
  allowedRecipientDomains: [],
  idempotencyHeader: 'Idempotency-Key',
  authHeader: null,
  secretConfigured: true,
  createdAt: '2026-12-13T12:00:00Z',
  updatedAt: '2026-12-13T12:00:00Z',
  revision: 2,
};

describe('createConnectionApi', () => {
  it('lê as conexões do espaço pelo BFF, sem cursor na última página', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [CONNECTION_BODY] } }),
    );

    const result = await createConnectionApi(client).listConnections(WORKSPACE);

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/ws%201/connections',
    });
    expect(result).toEqual({
      ok: true,
      value: { items: [CONNECTION_READ], nextCursor: null },
    });
  });

  it('pede a página seguinte pelo cursor', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [], nextCursor: 'c-2' } }),
    );

    const result = await createConnectionApi(client).listConnections({
      ...WORKSPACE,
      cursor: 'c 1',
    });

    expect(lastSent().url).toBe(
      '/panel-api/v1/workspaces/ws%201/connections?cursor=c+1',
    );
    expect(result).toEqual({
      ok: true,
      value: { items: [], nextCursor: 'c-2' },
    });
  });

  it('descarta o que o contrato não lista, como um segredo que viesse na resposta', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { items: [{ ...CONNECTION_BODY, secret: 'nunca-mostrar' }] },
      }),
    );

    const result = await createConnectionApi(client).listConnections(WORKSPACE);

    expect(JSON.stringify(result)).not.toContain('nunca-mostrar');
  });

  it('trata como resposta inesperada a conexão que sai do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { items: [{ ...CONNECTION_BODY, capacity: 0 }] },
      }),
    );

    const result = await createConnectionApi(client).listConnections(WORKSPACE);

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('trata como resposta inesperada a conexão sem as chamadas por minuto ou com a lista de domínios fora do contrato', async () => {
    const { ratePerMinute: _rate, ...withoutRate } = CONNECTION_BODY;
    const { allowedRecipientDomains: _domains, ...withoutDomains } =
      CONNECTION_BODY;
    const outOfContract = [
      withoutRate,
      { ...CONNECTION_BODY, ratePerMinute: 0 },
      { ...CONNECTION_BODY, ratePerMinute: 601 },
      withoutDomains,
      { ...CONNECTION_BODY, allowedRecipientDomains: 'exemplo.com' },
      { ...CONNECTION_BODY, allowedRecipientDomains: [''] },
    ];

    for (const connection of outOfContract) {
      const { client } = clientAnswering(() =>
        apiResponse({ body: { items: [connection] } }),
      );

      const result =
        await createConnectionApi(client).listConnections(WORKSPACE);

      expect(result).toMatchObject({
        ok: false,
        error: { kind: 'unexpected' },
      });
    }
  });

  it('lê as chamadas por minuto e os domínios dos destinatários', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          items: [
            {
              ...CONNECTION_BODY,
              type: 'email',
              ratePerMinute: 300,
              allowedRecipientDomains: ['exemplo.com', 'outro.com.br'],
            },
          ],
        },
      }),
    );

    const result = await createConnectionApi(client).listConnections(WORKSPACE);

    expect(result).toMatchObject({
      ok: true,
      value: {
        items: [
          {
            ratePerMinute: 300,
            allowedRecipientDomains: ['exemplo.com', 'outro.com.br'],
          },
        ],
      },
    });
  });

  it('cria a conexão só com o que foi preenchido, e o segredo vai no corpo', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 201, body: CONNECTION_BODY }),
    );

    const result = await createConnectionApi(client).createConnection({
      ...WRITING,
      name: 'API de pedidos',
      type: 'http',
      destination: 'https://api.exemplo.com',
      capacity: 5,
      ratePerMinute: 120,
      idempotencyHeader: 'Idempotency-Key',
      authHeader: undefined,
      secret: 'tok-123',
    });

    expect(lastSent()).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/ws%201/connections',
      body: {
        name: 'API de pedidos',
        type: 'http',
        destination: 'https://api.exemplo.com',
        capacity: 5,
        ratePerMinute: 120,
        idempotencyHeader: 'Idempotency-Key',
        secret: 'tok-123',
      },
    });
    expect(lastSent().body).not.toHaveProperty('authHeader');
    expect(lastSent().body).not.toHaveProperty('allowedRecipientDomains');
    expect(result).toEqual({ ok: true, value: CONNECTION_READ });
  });

  it('cria a conexão de e-mail com a lista de domínios, que vazia vai como lista vazia', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 201, body: CONNECTION_BODY }),
    );
    const email = {
      ...WRITING,
      name: 'Avisos',
      type: 'email' as const,
      destination: 'respostas@exemplo.com',
      capacity: 5,
      ratePerMinute: 60,
    };

    await createConnectionApi(client).createConnection({
      ...email,
      allowedRecipientDomains: ['exemplo.com'],
    });
    expect(lastSent().body).toMatchObject({
      allowedRecipientDomains: ['exemplo.com'],
    });
    await createConnectionApi(client).createConnection({
      ...email,
      allowedRecipientDomains: [],
    });
    expect(lastSent().body).toMatchObject({ allowedRecipientDomains: [] });
  });

  it('altera a conexão com a revisão lida no If-Match, o cabeçalho limpo como texto vazio e sem segredo quando não há novo', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: CONNECTION_BODY }),
    );

    await createConnectionApi(client).changeConnection({
      ...WRITING,
      connectionId: 'conn/1',
      revision: 2,
      name: 'API de pedidos',
      destination: 'https://api.exemplo.com',
      capacity: 8,
      ratePerMinute: 90,
      idempotencyHeader: '',
      secret: undefined,
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'PATCH',
      url: '/panel-api/v1/workspaces/ws%201/connections/conn%2F1',
      headers: { 'if-match': '"2"' },
      body: {
        name: 'API de pedidos',
        destination: 'https://api.exemplo.com',
        capacity: 8,
        ratePerMinute: 90,
        idempotencyHeader: '',
      },
    });
    expect(sent.body).not.toHaveProperty('secret');
    expect(sent.body).not.toHaveProperty('type');
    expect(sent.body).not.toHaveProperty('allowedRecipientDomains');
  });

  it('altera a lista de domínios: a vazia vai como lista vazia, para o serviço esvaziá-la', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: CONNECTION_BODY }),
    );

    await createConnectionApi(client).changeConnection({
      ...WRITING,
      connectionId: 'conn-1',
      revision: 2,
      name: 'Avisos',
      destination: 'respostas@exemplo.com',
      capacity: 5,
      ratePerMinute: 60,
      allowedRecipientDomains: [],
    });

    expect(lastSent().body).toMatchObject({ allowedRecipientDomains: [] });
  });

  it('remove a conexão com a revisão lida no If-Match, sem corpo na resposta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 204 }),
    );

    const result = await createConnectionApi(client).removeConnection({
      ...WRITING,
      connectionId: 'conn-1',
      revision: 2,
    });

    expect(lastSent()).toMatchObject({
      method: 'DELETE',
      url: '/panel-api/v1/workspaces/ws%201/connections/conn-1',
      headers: { 'if-match': '"2"' },
    });
    expect(result).toEqual({ ok: true, value: undefined });
  });

  it('devolve o code da recusa de remover uma conexão em uso, com o texto do painel', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 409,
        body: {
          error: {
            code: 'connection_in_use',
            message: 'texto do serviço',
          },
        },
      }),
    );

    const result = await createConnectionApi(client).removeConnection({
      ...WRITING,
      connectionId: 'conn-1',
      revision: 2,
    });

    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(result.error.problem?.type).toBe('connection_in_use');
      expect(connectionErrorMessage(result.error)).toBe(
        'Esta conexão é usada por uma versão publicada de um processo e não pode ser removida.',
      );
    }
  });
});
