import { act, renderHook, waitFor } from '@testing-library/react';

import type { WorkspaceAccess } from '@/core/session/session';
import { signInPageUrl } from '@/core/session/session-routes';
import { createAccessApi } from '@/shared/api/access-api';
import { createHttpClient } from '@/shared/api/http-client';
import { createPanelApi } from '@/shared/api/panel-api';
import { createSessionApi } from '@/shared/api/session-api';

import { useBffSession } from './use-bff-session';

const LEGAL: WorkspaceAccess = { id: 'w-1', name: 'Jurídico', permissions: [] };
const SALES: WorkspaceAccess = { id: 'w-2', name: 'Vendas', permissions: [] };

function answer(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function signedIn(recentWorkspaceIds?: readonly string[]): Response {
  return answer(200, {
    user: { displayName: 'Ana', personId: 'p-ana' },
    platformAdmin: false,
    workspaces: [LEGAL, SALES],
    ...(recentWorkspaceIds ? { recentWorkspaceIds } : {}),
  });
}

function unauthenticated(): Response {
  return answer(401, {
    error: { code: 'unauthenticated', message: 'Sua sessão expirou.' },
  });
}

function renderSession(sessionFetch: typeof fetch) {
  const api = createSessionApi(
    createHttpClient({ baseUrl: '', fetch: sessionFetch }),
  );
  const navigate = vi.fn<(url: string) => void>();
  const currentPath = () => '/quadro';
  const hook = renderHook(() => useBffSession({ api, navigate, currentPath }));
  return { ...hook, navigate };
}

beforeEach(() => {
  window.sessionStorage.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('useBffSession: os últimos espaços da conta', () => {
  it('sem espaço no endereço nem na aba, abre no primeiro recente que a pessoa alcança', async () => {
    const { result } = renderSession(
      vi.fn<typeof fetch>(async () => signedIn(['w-saiu', 'w-2', 'w-1'])),
    );

    await waitFor(() => expect(result.current.status).toBe('ready'));

    expect(result.current.activeWorkspace?.id).toBe('w-2');
    expect(result.current.recentWorkspaceIds).toEqual(['w-saiu', 'w-2', 'w-1']);
  });
});

const REFUSED_REQUESTS: readonly (readonly [string, () => Promise<unknown>])[] =
  [
    [
      'da API do painel',
      () => createPanelApi().board.listBoards({ workspaceId: 'w-1' }),
    ],
    ['da administração de acesso', () => createAccessApi().me()],
  ];

describe('useBffSession: o 401 de uma tela', () => {
  it.each(REFUSED_REQUESTS)(
    'num pedido %s, volta a /entrar',
    async (_origin, request) => {
      const sessionFetch = vi
        .fn<typeof fetch>(async () => unauthenticated())
        .mockImplementationOnce(async () => signedIn());
      const { result, navigate } = renderSession(sessionFetch);
      await waitFor(() => expect(result.current.status).toBe('ready'));
      vi.stubGlobal(
        'fetch',
        vi.fn(async () => unauthenticated()),
      );

      await act(async () => {
        await request();
      });

      await waitFor(() =>
        expect(navigate).toHaveBeenCalledWith(signInPageUrl('/quadro')),
      );
    },
  );
});
