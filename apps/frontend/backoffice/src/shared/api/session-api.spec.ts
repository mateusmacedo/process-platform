import { createHttpClient } from './http-client';
import { createSessionApi, type SessionApi } from './session-api';

interface FakeResponse {
  readonly status: number;
  readonly body?: unknown;
  readonly text?: string;
}

function respondWith({ status, body, text }: FakeResponse): typeof fetch {
  return vi.fn(async () => {
    const payload = text ?? JSON.stringify(body ?? null);
    return new Response(payload, { status });
  });
}

function sessionApiOver(send: typeof fetch): SessionApi {
  return createSessionApi(createHttpClient({ baseUrl: '', fetch: send }));
}

describe('createSessionApi: current', () => {
  it('lê a sessão pela própria origem do painel', async () => {
    const send = respondWith({
      status: 200,
      body: { user: { displayName: 'Ana', email: 'ana@example.com' } },
    });

    const check = await sessionApiOver(send).current();

    expect(check).toEqual({
      kind: 'signed-in',
      user: { displayName: 'Ana' },
      access: { platformAdmin: false, workspaces: [] },
    });
    expect(send).toHaveBeenCalledWith(
      '/auth/session',
      expect.objectContaining({ method: 'GET' }),
    );
  });

  it('lê o ID interno da pessoa quando o BFF o informa', async () => {
    const api = sessionApiOver(
      respondWith({
        status: 200,
        body: { user: { displayName: 'Ana', personId: 'p-1' } },
      }),
    );

    expect(await api.current()).toEqual({
      kind: 'signed-in',
      user: { displayName: 'Ana', personId: 'p-1' },
      access: { platformAdmin: false, workspaces: [] },
    });
  });

  it.each<[string, unknown]>([
    ['vem vazio', ''],
    ['não é texto', 7],
    ['vem nulo', null],
  ])(
    'quando o ID da pessoa %s, a sessão segue válida sem ele',
    async (_, personId) => {
      const api = sessionApiOver(
        respondWith({
          status: 200,
          body: { user: { displayName: 'Ana', personId } },
        }),
      );

      const check = await api.current();

      expect(check).toEqual({
        kind: 'signed-in',
        user: { displayName: 'Ana' },
        access: { platformAdmin: false, workspaces: [] },
      });
      expect(check).not.toHaveProperty('user.personId');
    },
  );

  it('lê a autorização que o BFF repassa da API', async () => {
    const api = sessionApiOver(
      respondWith({
        status: 200,
        body: {
          user: { displayName: 'Ana' },
          platformAdmin: true,
          workspaces: [
            { id: 'w-1', name: 'Jurídico', permissions: ['boards:read'] },
          ],
        },
      }),
    );

    expect(await api.current()).toMatchObject({
      access: {
        platformAdmin: true,
        workspaces: [
          { id: 'w-1', name: 'Jurídico', permissions: ['boards:read'] },
        ],
      },
    });
  });

  it.each<[string, unknown, unknown]>([
    ['a lista de workspaces não é uma lista', 'w-1', []],
    ['o workspace não é um objeto', ['w-1'], []],
    ['o workspace vem sem id', [{ name: 'Jurídico' }], []],
    ['o workspace vem sem nome', [{ id: 'w-1' }], []],
    [
      'as permissões não são uma lista',
      [{ id: 'w-1', name: 'Jurídico', permissions: 'boards:read' }],
      [{ id: 'w-1', name: 'Jurídico', permissions: [] }],
    ],
    [
      'uma permissão não é texto',
      [{ id: 'w-1', name: 'Jurídico', permissions: ['boards:read', 7] }],
      [{ id: 'w-1', name: 'Jurídico', permissions: ['boards:read'] }],
    ],
  ])(
    'quando %s, a sessão segue válida sem a parte fora do formato',
    async (_, workspaces, expected) => {
      const api = sessionApiOver(
        respondWith({
          status: 200,
          body: {
            user: { displayName: 'Ana' },
            platformAdmin: 'sim',
            workspaces,
          },
        }),
      );

      expect(await api.current()).toEqual({
        kind: 'signed-in',
        user: { displayName: 'Ana' },
        access: { platformAdmin: false, workspaces: expected },
      });
    },
  );

  it('sem sessão no BFF, diz que a pessoa não está logada', async () => {
    const api = sessionApiOver(
      respondWith({ status: 401, body: { error: {} } }),
    );

    expect(await api.current()).toEqual({ kind: 'signed-out' });
  });

  it.each<[string, FakeResponse]>([
    ['o BFF está fora do ar', { status: 502, body: { error: {} } }],
    ['a resposta não tem usuário', { status: 200, body: {} }],
    ['o usuário não é um objeto', { status: 200, body: { user: 'Ana' } }],
    ['o nome vem vazio', { status: 200, body: { user: { displayName: '' } } }],
    ['o nome não é texto', { status: 200, body: { user: { displayName: 7 } } }],
    ['o corpo não é JSON', { status: 200, text: '<html>' }],
  ])('quando %s, a sessão fica sem resposta confiável', async (_, response) => {
    const api = sessionApiOver(respondWith(response));

    expect(await api.current()).toEqual({ kind: 'unavailable' });
  });

  it('falha de rede vira valor, sem exceção', async () => {
    const api = sessionApiOver(
      vi.fn(async () => {
        throw new TypeError('Failed to fetch');
      }),
    );

    expect(await api.current()).toEqual({ kind: 'unavailable' });
  });

  it('por padrão, usa o cliente HTTP do painel com o fetch global', async () => {
    vi.stubGlobal('fetch', respondWith({ status: 401 }));

    expect(await createSessionApi().current()).toEqual({ kind: 'signed-out' });

    vi.unstubAllGlobals();
  });
});

describe('createSessionApi: end', () => {
  it('encerra a sessão e devolve o endereço de sair do provedor', async () => {
    const send = respondWith({
      status: 200,
      body: { logoutUrl: 'https://idp.example/logout' },
    });

    const logoutUrl = await sessionApiOver(send).end();

    expect(logoutUrl).toBe('https://idp.example/logout');
    expect(send).toHaveBeenCalledWith(
      '/auth/logout',
      expect.objectContaining({ method: 'POST' }),
    );
  });

  it.each<[string, FakeResponse]>([
    ['o BFF recusa', { status: 403, body: { error: {} } }],
    ['a resposta não traz o endereço', { status: 200, body: {} }],
    ['o endereço não é texto', { status: 200, body: { logoutUrl: 1 } }],
  ])('quando %s, não há endereço de sair', async (_, response) => {
    const api = sessionApiOver(respondWith(response));

    expect(await api.end()).toBeNull();
  });
});
