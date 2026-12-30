import type { ApiResult } from './api-result';
import { fakeConnection, fakeConnectionApi } from './connection-api-fake';

const WORKSPACE = { workspaceId: 'w-1' };
const WRITING = { ...WORKSPACE, idempotencyKey: 'k-1' };

function codeOf(result: ApiResult<unknown>): string | undefined {
  return result.ok ? undefined : result.error.problem?.type;
}

describe('fakeConnectionApi', () => {
  it('lista só as conexões do espaço pedido', async () => {
    const api = fakeConnectionApi([
      fakeConnection(),
      fakeConnection({ connectionId: 'conn-2', workspaceId: 'w-2' }),
    ]);

    const result = await api.listConnections(WORKSPACE);

    expect(
      result.ok && result.value.items.map((item) => item.connectionId),
    ).toEqual(['conn-1']);
  });

  it('guarda o segredo recebido sem nunca devolvê-lo e numera as conexões novas', async () => {
    const api = fakeConnectionApi([fakeConnection()]);

    const created = await api.createConnection({
      ...WRITING,
      name: 'Pagamentos',
      type: 'http',
      destination: 'https://pagamentos.exemplo.com',
      capacity: 5,
      ratePerMinute: 60,
      authHeader: 'Authorization',
      secret: 'tok',
    });

    expect(created.ok && created.value.connectionId).toBe('conn-2');
    expect(JSON.stringify(created)).not.toContain('tok');
    expect(api.secrets().get('conn-2')).toBe('tok');
  });

  it('recusa o nome repetido no espaço, na criação e na alteração, mas não a conexão com o próprio nome', async () => {
    const api = fakeConnectionApi([
      fakeConnection(),
      fakeConnection({ connectionId: 'conn-2', name: 'Outra' }),
    ]);
    const base = {
      ...WRITING,
      destination: 'https://a.com',
      capacity: 5,
      ratePerMinute: 60,
    };

    const creation = await api.createConnection({
      ...base,
      name: 'Outra',
      type: 'http',
    });
    const taken = await api.changeConnection({
      ...base,
      connectionId: 'conn-1',
      revision: 1,
      name: 'Outra',
    });
    const own = await api.changeConnection({
      ...base,
      connectionId: 'conn-1',
      revision: 1,
      name: 'API de pedidos',
    });

    expect(codeOf(creation)).toBe('connection_name_taken');
    expect(codeOf(taken)).toBe('connection_name_taken');
    expect(own.ok).toBe(true);
  });

  it('confere a revisão e a existência da conexão ao alterar e ao remover', async () => {
    const api = fakeConnectionApi([fakeConnection()]);
    const change = {
      ...WRITING,
      name: 'API de pedidos',
      destination: 'https://a.com',
      capacity: 5,
      ratePerMinute: 60,
    };

    const missingChange = await api.changeConnection({
      ...change,
      connectionId: 'nao-existe',
      revision: 1,
    });
    const staleChange = await api.changeConnection({
      ...change,
      connectionId: 'conn-1',
      revision: 9,
    });
    const missingRemoval = await api.removeConnection({
      ...WRITING,
      connectionId: 'nao-existe',
      revision: 1,
    });
    const staleRemoval = await api.removeConnection({
      ...WRITING,
      connectionId: 'conn-1',
      revision: 9,
    });

    expect(codeOf(missingChange)).toBe('connection_not_found');
    expect(codeOf(staleChange)).toBe('precondition_failed');
    expect(codeOf(missingRemoval)).toBe('connection_not_found');
    expect(codeOf(staleRemoval)).toBe('precondition_failed');
  });

  it('só remove a conexão que nenhuma versão publicada usa, e apaga o segredo dela', async () => {
    const api = fakeConnectionApi([
      fakeConnection({ secretConfigured: true, authHeader: 'Authorization' }),
    ]);
    await api.changeConnection({
      ...WRITING,
      connectionId: 'conn-1',
      revision: 1,
      name: 'API de pedidos',
      destination: 'https://a.com',
      capacity: 5,
      ratePerMinute: 60,
      secret: 'tok',
    });
    api.markInUse('conn-1');

    const refused = await api.removeConnection({
      ...WRITING,
      connectionId: 'conn-1',
      revision: 2,
    });

    expect(codeOf(refused)).toBe('connection_in_use');
    expect(api.secrets().size).toBe(1);
  });

  it('recusa o segredo sem o cabeçalho dele e o cabeçalho sem segredo, com a mensagem do serviço e sem fields', async () => {
    const api = fakeConnectionApi([fakeConnection()]);
    const base = {
      ...WRITING,
      destination: 'https://a.com',
      capacity: 5,
      ratePerMinute: 60,
    };

    const secretOnly = await api.createConnection({
      ...base,
      name: 'Nova',
      type: 'http',
      secret: 'tok',
    });
    const headerOnly = await api.changeConnection({
      ...base,
      connectionId: 'conn-1',
      revision: 1,
      name: 'API de pedidos',
      authHeader: 'Authorization',
    });

    expect(codeOf(secretOnly)).toBe('invalid_input');
    expect(codeOf(headerOnly)).toBe('invalid_input');
    expect(!headerOnly.ok && headerOnly.error.problem?.fields).toBeUndefined();
    expect(!headerOnly.ok && headerOnly.error.problem?.title).toContain(
      'andam juntos',
    );
    expect(api.connections()).toHaveLength(1);
  });

  it('limpa o cabeçalho com texto vazio e tira o segredo junto com o cabeçalho dele', async () => {
    const api = fakeConnectionApi([
      fakeConnection({
        idempotencyHeader: 'Idempotency-Key',
        authHeader: 'Authorization',
        secretConfigured: true,
      }),
    ]);
    api.setSecret('conn-1', 'tok');

    const result = await api.changeConnection({
      ...WRITING,
      connectionId: 'conn-1',
      revision: 1,
      name: 'API de pedidos',
      destination: 'https://a.com',
      capacity: 5,
      ratePerMinute: 60,
      idempotencyHeader: '',
      authHeader: '',
      secret: '',
    });

    expect(result.ok && result.value).toMatchObject({
      idempotencyHeader: null,
      authHeader: null,
      secretConfigured: false,
    });
    expect(api.secrets().size).toBe(0);
  });

  it('guarda as chamadas por minuto e os domínios; a alteração sem lista mantém a lista e a lista vazia a esvazia', async () => {
    const api = fakeConnectionApi();
    const base = {
      ...WRITING,
      destination: 'respostas@exemplo.com',
      capacity: 5,
      ratePerMinute: 120,
    };
    const created = await api.createConnection({
      ...base,
      name: 'Avisos',
      type: 'email',
      allowedRecipientDomains: ['exemplo.com'],
    });
    const id = created.ok ? created.value.connectionId : '';

    const kept = await api.changeConnection({
      ...base,
      connectionId: id,
      revision: 1,
      name: 'Avisos',
      ratePerMinute: 30,
    });
    const emptied = await api.changeConnection({
      ...base,
      connectionId: id,
      revision: 2,
      name: 'Avisos',
      allowedRecipientDomains: [],
    });

    expect(created.ok && created.value).toMatchObject({
      ratePerMinute: 120,
      allowedRecipientDomains: ['exemplo.com'],
    });
    expect(kept.ok && kept.value).toMatchObject({
      ratePerMinute: 30,
      allowedRecipientDomains: ['exemplo.com'],
    });
    expect(emptied.ok && emptied.value.allowedRecipientDomains).toEqual([]);
  });

  it('a próxima chamada que falha é só uma', async () => {
    const api = fakeConnectionApi();
    api.failNext('listConnections', {
      ok: false,
      error: { kind: 'server', message: 'x' },
    });

    const first = await api.listConnections(WORKSPACE);
    const second = await api.listConnections(WORKSPACE);

    expect(first.ok).toBe(false);
    expect(second.ok).toBe(true);
  });
});
