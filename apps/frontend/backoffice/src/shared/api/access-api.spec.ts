import { accessErrorMessage, createAccessApi } from './access-api';
import { API_ERROR_MESSAGES, failed } from './api-result';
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

const WORKSPACE = { id: 'w-1', name: 'Jurídico', permissions: ['boards:read'] };
const ROLE = { id: 'r-1', name: 'Leitor', permissions: ['boards:read'] };
const MEMBER = {
  personId: 'p-1',
  name: 'Ana',
  email: 'ana@example.com',
  roles: ['r-1'],
};

describe('createAccessApi', () => {
  it('lê o catálogo de permissões pelo BFF', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: ['boards:read', 'tasks:read'] }),
    );

    const result = await api.permissions();

    expect(result).toEqual({ ok: true, value: ['boards:read', 'tasks:read'] });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/permissions',
      method: 'GET',
    });
  });

  it('busca pessoas com a query e o cursor', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({
        body: {
          items: [{ id: 'p-1', name: 'Ana', email: 'ana@example.com' }],
          nextCursor: 'c-2',
        },
      }),
    );

    const result = await api.searchPeople({
      query: 'ana silva',
      cursor: 'c-1',
    });

    expect(result).toEqual({
      ok: true,
      value: {
        items: [{ id: 'p-1', name: 'Ana', email: 'ana@example.com' }],
        nextCursor: 'c-2',
      },
    });
    expect(lastSent(fetchMock).url).toBe(
      '/access/people?query=ana+silva&cursor=c-1',
    );
  });

  it('busca pessoas sem cursor na primeira página', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { items: [] } }),
    );

    const result = await api.searchPeople({ query: 'bia' });

    expect(result).toEqual({
      ok: true,
      value: { items: [], nextCursor: null },
    });
    expect(lastSent(fetchMock).url).toBe('/access/people?query=bia');
  });

  it('lista a primeira página de espaços sem cursor', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { items: [WORKSPACE], nextCursor: 'c-2' } }),
    );

    const result = await api.workspaces();

    expect(result).toEqual({
      ok: true,
      value: { items: [WORKSPACE], nextCursor: 'c-2' },
    });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/workspaces',
      method: 'GET',
    });
  });

  it('lista a página seguinte de espaços com o cursor', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { items: [WORKSPACE] } }),
    );

    const result = await api.workspaces({ cursor: 'c=2' });

    expect(result).toEqual({
      ok: true,
      value: { items: [WORKSPACE], nextCursor: null },
    });
    expect(lastSent(fetchMock).url).toBe('/access/workspaces?cursor=c%3D2');
  });

  it('cria um espaço de trabalho', async () => {
    const creating = apiAnswering(
      apiResponse({ status: 201, body: WORKSPACE }),
    );
    expect(await creating.api.createWorkspace('Jurídico')).toEqual({
      ok: true,
      value: WORKSPACE,
    });
    expect(lastSent(creating.fetchMock)).toMatchObject({
      url: '/access/workspaces',
      method: 'POST',
      body: { name: 'Jurídico' },
    });
  });

  it('lê o espaço com papéis e membros, com o id escapado no caminho', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { ...WORKSPACE, roles: [ROLE], members: [MEMBER] } }),
    );

    const result = await api.workspace('w/1');

    expect(result).toEqual({
      ok: true,
      value: { ...WORKSPACE, roles: [ROLE], members: [MEMBER] },
    });
    expect(lastSent(fetchMock).url).toBe('/access/workspaces/w%2F1');
  });

  it('cria e edita papéis', async () => {
    const creating = apiAnswering(apiResponse({ status: 201, body: ROLE }));
    await creating.api.createRole({
      workspaceId: 'w-1',
      role: { name: 'Leitor', permissions: ['boards:read'] },
    });
    expect(lastSent(creating.fetchMock)).toMatchObject({
      url: '/access/workspaces/w-1/roles',
      method: 'POST',
      body: { name: 'Leitor', permissions: ['boards:read'] },
    });

    const updating = apiAnswering(apiResponse({ body: ROLE }));
    const result = await updating.api.updateRole({
      workspaceId: 'w-1',
      roleId: 'r-1',
      role: { name: 'Leitor', permissions: ['boards:read'] },
    });
    expect(result).toEqual({ ok: true, value: ROLE });
    expect(lastSent(updating.fetchMock)).toMatchObject({
      url: '/access/workspaces/w-1/roles/r-1',
      method: 'PUT',
    });
  });

  it('inclui e remove membros', async () => {
    const assigning = apiAnswering(apiResponse({ body: MEMBER }));
    const assigned = await assigning.api.assignMember({
      workspaceId: 'w-1',
      personId: 'p-1',
      roles: ['r-1'],
    });
    expect(assigned).toEqual({ ok: true, value: MEMBER });
    expect(lastSent(assigning.fetchMock)).toMatchObject({
      url: '/access/workspaces/w-1/members/p-1',
      method: 'PUT',
      body: { roles: ['r-1'] },
    });

    const removing = apiAnswering(apiResponse({ status: 204 }));
    const removed = await removing.api.removeMember({
      workspaceId: 'w-1',
      personId: 'p-1',
    });
    expect(removed).toEqual({ ok: true, value: undefined });
    expect(lastSent(removing.fetchMock).method).toBe('DELETE');
  });

  it('recusa a resposta fora do formato, inclusive a lista sem página', async () => {
    const { api } = apiAnswering(apiResponse({ body: [WORKSPACE] }));

    const result = await api.workspaces();

    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'unexpected', status: 200 },
    });
  });

  it('devolve o erro do access com a mensagem dele', async () => {
    const { api } = apiAnswering(
      apiResponse({
        status: 403,
        body: { error: { code: 'forbidden', message: 'Sem permissão' } },
      }),
    );

    const result = await api.workspace('w-1');

    expect(result.ok).toBe(false);
    expect(!result.ok && accessErrorMessage(result.error)).toBe(
      'Sem permissão',
    );
  });
});

describe('accessErrorMessage', () => {
  it('pede para entrar de novo quando a sessão expirou', () => {
    const error = failed({ kind: 'unexpected', status: 401 }).error;

    expect(accessErrorMessage(error)).toBe(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });

  it('explica a falta de permissão quando o access não mandou mensagem', () => {
    const error = failed({ kind: 'unexpected', status: 403 }).error;

    expect(accessErrorMessage(error)).toBe(
      'Você não tem permissão para fazer isso.',
    );
  });

  it('não repete a mensagem do servidor num erro dele', () => {
    const error = failed({
      kind: 'server',
      status: 502,
      problem: { type: 'access_unavailable', title: 'Fora do ar', status: 502 },
    }).error;

    expect(accessErrorMessage(error)).toBe(API_ERROR_MESSAGES.server);
  });

  it('usa a mensagem padrão sem resposta do servidor', () => {
    expect(accessErrorMessage(failed({ kind: 'network' }).error)).toBe(
      API_ERROR_MESSAGES.network,
    );
  });
});
