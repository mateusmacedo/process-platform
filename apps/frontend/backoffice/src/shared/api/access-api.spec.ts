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
const ROLE = {
  id: 'r-1',
  name: 'Leitor',
  permissions: ['boards:read'],
  revision: 3,
};
const MEMBER = {
  revision: 3,
  personId: 'p-1',
  name: 'Ana',
  email: 'ana@example.com',
  roles: ['r-1'],
  status: 'active',
  groups: [{ kind: 'group', id: 'g-1' }],
  attributes: { regiao: 'Sul' },
};
const GROUP = {
  id: 'g-1',
  kind: 'group',
  name: 'Fiscal',
  members: ['p-1'],
  revision: 4,
};
const DETAILS = {
  ...WORKSPACE,
  revision: 2,
  roles: [ROLE],
  groups: [GROUP],
  members: [MEMBER],
};

describe('createAccessApi', () => {
  it('lê quem está logado e os espaços dele pelo BFF', async () => {
    const me = {
      id: 'p-1',
      name: 'Ana',
      email: 'ana@example.com',
      active: true,
      platformAdmin: false,
      workspaces: [WORKSPACE],
    };
    const { api, fetchMock } = apiAnswering(apiResponse({ body: me }));

    const result = await api.me();

    expect(result).toEqual({ ok: true, value: me });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/me',
      method: 'GET',
    });
  });

  it('recusa o perfil sem espaços em formato de lista', async () => {
    const { api } = apiAnswering(
      apiResponse({ body: { id: 'p-1', workspaces: 'nenhum' } }),
    );

    const result = await api.me();

    expect(result).toEqual(failed({ kind: 'unexpected', status: 200 }));
  });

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
        items: [
          { id: 'p-1', name: 'Ana', email: 'ana@example.com', active: true },
        ],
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
    expect(
      await creating.api.createWorkspace({
        name: 'Jurídico',
        idempotencyKey: 'chave-1',
      }),
    ).toEqual({
      ok: true,
      value: WORKSPACE,
    });
    expect(lastSent(creating.fetchMock)).toMatchObject({
      url: '/access/workspaces',
      method: 'POST',
      body: { name: 'Jurídico' },
    });
  });

  it('lê o espaço com papéis, diretório e membros, com o id escapado no caminho', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ body: DETAILS }));

    const result = await api.workspace('w/1');

    expect(result).toEqual({ ok: true, value: DETAILS });
    expect(lastSent(fetchMock).url).toBe('/access/workspaces/w%2F1');
  });

  it('renomeia um workspace por PATCH', async () => {
    const renamed = { ...WORKSPACE, name: 'Contencioso' };
    const renaming = apiAnswering(apiResponse({ body: renamed }));

    const result = await renaming.api.renameWorkspace({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      name: 'Contencioso',
      revision: 2,
    });

    expect(result).toEqual({ ok: true, value: renamed });
    expect(lastSent(renaming.fetchMock)).toMatchObject({
      url: '/access/workspaces/w-1',
      method: 'PATCH',
      headers: { 'if-match': '"2"' },
      body: { name: 'Contencioso' },
    });
  });

  it('falha quando o access responde ao renomear com um corpo que o painel não entende', async () => {
    const renaming = apiAnswering(apiResponse({ body: { ok: true } }));

    const result = await renaming.api.renameWorkspace({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      name: 'Contencioso',
      revision: 2,
    });

    expect(result.ok).toBe(false);
  });

  it('exclui um workspace por DELETE, com o id escapado no caminho', async () => {
    const deleting = apiAnswering(apiResponse({ status: 204 }));

    const result = await deleting.api.deleteWorkspace({
      workspaceId: 'w/1',
      idempotencyKey: 'chave-1',
      revision: 2,
    });

    expect(result).toEqual({ ok: true, value: undefined });
    expect(lastSent(deleting.fetchMock)).toMatchObject({
      url: '/access/workspaces/w%2F1',
      method: 'DELETE',
      headers: { 'if-match': '"2"' },
    });
  });

  it('exclui um papel por DELETE, com os ids escapados no caminho', async () => {
    const deleting = apiAnswering(apiResponse({ status: 204 }));

    const result = await deleting.api.deleteRole({
      idempotencyKey: 'chave-1',
      workspaceId: 'w/1',
      roleId: 'r/1',
      revision: 3,
    });

    expect(result).toEqual({ ok: true, value: undefined });
    expect(lastSent(deleting.fetchMock)).toMatchObject({
      url: '/access/workspaces/w%2F1/roles/r%2F1',
      method: 'DELETE',
      headers: { 'if-match': '"3"' },
    });
  });

  it('cria e edita papéis', async () => {
    const creating = apiAnswering(apiResponse({ status: 201, body: ROLE }));
    await creating.api.createRole({
      idempotencyKey: 'chave-1',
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
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      roleId: 'r-1',
      role: { name: 'Leitor', permissions: ['boards:read'] },
      revision: 3,
    });
    expect(result).toEqual({ ok: true, value: ROLE });
    expect(lastSent(updating.fetchMock)).toMatchObject({
      url: '/access/workspaces/w-1/roles/r-1',
      method: 'PUT',
      headers: { 'if-match': '"3"' },
    });
  });

  it('inclui e remove membros', async () => {
    const assigning = apiAnswering(apiResponse({ body: MEMBER }));
    const assigned = await assigning.api.assignMember({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      personId: 'p-1',
      roles: ['r-1'],
      revision: 0,
    });
    expect(assigned).toEqual({ ok: true, value: MEMBER });
    expect(lastSent(assigning.fetchMock)).toMatchObject({
      url: '/access/workspaces/w-1/members/p-1',
      method: 'PUT',
      headers: { 'if-match': '"0"' },
      body: { roles: ['r-1'] },
    });

    const removing = apiAnswering(apiResponse({ status: 204 }));
    const removed = await removing.api.removeMember({
      idempotencyKey: 'chave-1',
      workspaceId: 'w-1',
      personId: 'p-1',
      revision: 5,
    });
    expect(removed).toEqual({ ok: true, value: undefined });
    expect(lastSent(removing.fetchMock)).toMatchObject({
      method: 'DELETE',
      headers: { 'if-match': '"5"' },
    });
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

  it('usa o texto do painel para o nome de agrupamento repetido', () => {
    const error = failed({
      kind: 'unexpected',
      status: 409,
      problem: {
        type: 'group_name_taken',
        title: 'Outro agrupamento deste tipo já tem esse nome',
        status: 409,
      },
    }).error;

    expect(accessErrorMessage(error)).toBe(
      'Já existe outro grupo, cargo ou unidade do mesmo tipo com esse nome.',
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
