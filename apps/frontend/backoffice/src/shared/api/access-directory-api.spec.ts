import { createAccessApi } from './access-api';
import { failed } from './api-result';
import { apiResponse, sentRequest } from './api-test-kit';
import { createHttpClient } from './http-client';

function apiAnswering(response: Response) {
  const fetchMock = vi.fn(async () => response);
  const api = createAccessApi(
    createHttpClient({ baseUrl: '', fetch: fetchMock }),
  );
  return { api, fetchMock };
}

function lastSent(fetchMock: ReturnType<typeof vi.fn>) {
  return sentRequest(fetchMock.mock.calls.at(-1) as Parameters<typeof fetch>);
}

const GROUP = {
  id: 'g-1',
  kind: 'position',
  name: 'Gerente',
  members: ['p-1', 'p-2'],
  revision: 4,
};

describe('createAccessApi: diretório do espaço', () => {
  it('cria o agrupamento com o tipo, o nome e as pessoas', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ status: 201, body: GROUP }),
    );

    const result = await api.createGroup({
      idempotencyKey: 'chave-1',
      workspaceId: 'w/1',
      kind: 'position',
      group: { name: 'Gerente', members: ['p-1', 'p-2'] },
    });

    expect(result).toEqual({ ok: true, value: GROUP });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/workspaces/w%2F1/groups',
      method: 'POST',
      body: { kind: 'position', name: 'Gerente', members: ['p-1', 'p-2'] },
    });
  });

  it('altera o agrupamento sem mandar o tipo, que não muda', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ body: GROUP }));

    const result = await api.updateGroup({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      groupId: 'g/1',
      group: { name: 'Gerente', members: [] },
      revision: 4,
    });

    expect(result).toEqual({ ok: true, value: GROUP });
    const sent = lastSent(fetchMock);
    expect(sent.url).toBe('/access/workspaces/w-1/groups/g%2F1');
    expect(sent.method).toBe('PUT');
    expect(sent.headers['if-match']).toBe('"4"');
    expect(sent.body).toEqual({ name: 'Gerente', members: [] });
  });

  it('exclui o agrupamento por DELETE', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ status: 204 }));

    const result = await api.deleteGroup({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      groupId: 'g-1',
      revision: 4,
    });

    expect(result).toEqual({ ok: true, value: undefined });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/workspaces/w-1/groups/g-1',
      method: 'DELETE',
      headers: { 'if-match': '"4"' },
    });
  });

  it('grava todos os atributos do membro de uma vez e lê o membro', async () => {
    const member = {
      personId: 'p/1',
      name: 'Ana',
      email: 'ana@example.com',
      roles: ['r-1'],
      status: 'active',
      groups: [{ kind: 'position', id: 'g-1' }],
      attributes: { regiao: 'Sul' },
      revision: 6,
    };
    const { api, fetchMock } = apiAnswering(apiResponse({ body: member }));

    const result = await api.changeMemberAttributes({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      personId: 'p/1',
      attributes: { regiao: 'Sul' },
      revision: 6,
    });

    expect(result).toEqual({ ok: true, value: member });
    const sent = lastSent(fetchMock);
    expect(sent.url).toBe('/access/workspaces/w-1/members/p%2F1/attributes');
    expect(sent.method).toBe('PUT');
    expect(sent.headers['if-match']).toBe('"6"');
    expect(sent.body).toEqual({ attributes: { regiao: 'Sul' } });
  });

  it('recusa o agrupamento devolvido fora do formato', async () => {
    const { api } = apiAnswering(
      apiResponse({ status: 201, body: { ...GROUP, kind: 'team' } }),
    );

    const result = await api.createGroup({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      kind: 'group',
      group: { name: 'Fiscal', members: [] },
    });

    expect(result).toEqual(failed({ kind: 'unexpected', status: 201 }));
  });
});
