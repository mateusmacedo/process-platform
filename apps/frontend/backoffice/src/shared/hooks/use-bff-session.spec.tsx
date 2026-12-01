import { act, renderHook, waitFor } from '@testing-library/react';
import type { Mock } from 'vitest';

import { ACTIVE_WORKSPACE_STORAGE_KEY } from '@/core/session/active-workspace';
import type { SessionAccess, WorkspaceAccess } from '@/core/session/session';
import type { SessionApi, SessionCheck } from '@/shared/api/session-api';

import { useBffSession } from './use-bff-session';

interface Harness {
  readonly api: SessionApi;
  readonly navigate: Mock<(url: string) => void>;
  readonly currentPath: () => string;
}

interface HarnessOptions {
  readonly check: SessionCheck;
  readonly path?: string;
  readonly logoutUrl?: string | null;
}

function harness({
  check,
  path = '/quadro',
  logoutUrl = 'https://idp.example/logout',
}: HarnessOptions): Harness {
  return {
    api: {
      current: vi.fn(async () => check),
      end: vi.fn(async () => logoutUrl),
    },
    navigate: vi.fn<(url: string) => void>(),
    currentPath: () => path,
  };
}

const LEGAL: WorkspaceAccess = {
  id: 'w-1',
  name: 'Jurídico',
  permissions: ['boards:read'],
};
const SALES: WorkspaceAccess = {
  id: 'w-2',
  name: 'Vendas',
  permissions: ['boards:read', 'tasks:read'],
};

const SIGNED_IN: SessionCheck = {
  kind: 'signed-in',
  user: { displayName: 'Ana' },
  access: { platformAdmin: false, workspaces: [LEGAL] },
};

function signedInWith(access: SessionAccess): SessionCheck {
  return { ...SIGNED_IN, access };
}

const WITH_TWO_WORKSPACES = signedInWith({
  platformAdmin: false,
  workspaces: [LEGAL, SALES],
});

describe('useBffSession', () => {
  beforeEach(() => {
    window.localStorage.clear();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('começa carregando e fica pronta com quem está logado', async () => {
    const options = harness({ check: SIGNED_IN });

    const { result } = renderHook(() => useBffSession(options));

    expect(result.current.status).toBe('loading');
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.user).toEqual({ displayName: 'Ana' });
    expect(result.current.platformAdmin).toBe(false);
    expect(result.current.workspaces).toEqual([LEGAL]);
    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('sem escolha guardada, usa o primeiro workspace e só as permissões dele', async () => {
    const options = harness({ check: WITH_TWO_WORKSPACES });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(LEGAL);
    expect([...result.current.permissions]).toEqual(['boards:read']);
  });

  it('usa o workspace guardado no navegador', async () => {
    window.localStorage.setItem(ACTIVE_WORKSPACE_STORAGE_KEY, 'w-2');
    const options = harness({ check: WITH_TWO_WORKSPACES });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(SALES);
    expect([...result.current.permissions].sort()).toEqual([
      'boards:read',
      'tasks:read',
    ]);
  });

  it('escolher um workspace troca as permissões e guarda a escolha', async () => {
    const options = harness({ check: WITH_TWO_WORKSPACES });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.selectWorkspace?.('w-2'));

    expect(result.current.activeWorkspace).toEqual(SALES);
    expect(result.current.permissions.has('tasks:read')).toBe(true);
    expect(window.localStorage.getItem(ACTIVE_WORKSPACE_STORAGE_KEY)).toBe(
      'w-2',
    );
  });

  it('com o armazenamento bloqueado, usa o primeiro workspace e a troca vale até recarregar', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('bloqueado');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('bloqueado');
    });
    const options = harness({ check: WITH_TWO_WORKSPACES });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(LEGAL);

    act(() => result.current.selectWorkspace?.('w-2'));

    expect(result.current.activeWorkspace).toEqual(SALES);
  });

  it('sem nenhum workspace, fica pronta sem workspace ativo e sem permissões', async () => {
    const options = harness({
      check: signedInWith({ platformAdmin: false, workspaces: [] }),
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.workspaces).toEqual([]);
    expect(result.current.activeWorkspace).toBeUndefined();
    expect(result.current.permissions.size).toBe(0);
    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('repassa quem administra a plataforma', async () => {
    const options = harness({
      check: signedInWith({ platformAdmin: true, workspaces: [] }),
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.platformAdmin).toBe(true));
  });

  it('sem sessão, manda para a página de entrar com o caminho de volta e segue carregando', async () => {
    const options = harness({
      check: { kind: 'signed-out' },
      path: '/processos/tarefas?x=1',
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() =>
      expect(options.navigate).toHaveBeenCalledWith(
        '/entrar?returnTo=%2Fprocessos%2Ftarefas%3Fx%3D1',
      ),
    );
    expect(result.current.status).toBe('loading');
  });

  it.each(['/entrar', '/entrar?erro=invalido'])(
    'em %s, sem sessão, não navega e a sessão fica expirada',
    async (path) => {
      const options = harness({ check: { kind: 'signed-out' }, path });

      const { result } = renderHook(() => useBffSession(options));

      await waitFor(() => expect(result.current.status).toBe('expired'));
      expect(options.navigate).not.toHaveBeenCalled();
    },
  );

  it('com o BFF fora do ar, mostra um erro seguro e não manda para o login', async () => {
    const options = harness({ check: { kind: 'unavailable' } });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.error).toBe(
      'Não foi possível verificar sua sessão agora.',
    );
    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('não muda o estado depois de desmontar', async () => {
    const options = harness({ check: { kind: 'signed-out' } });

    const { unmount } = renderHook(() => useBffSession(options));
    unmount();
    await act(async () => undefined);

    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('entrar leva ao BFF com o caminho atual', async () => {
    const options = harness({ check: SIGNED_IN, path: '/quadro' });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.signIn?.());

    expect(options.navigate).toHaveBeenCalledWith(
      '/auth/login?returnTo=%2Fquadro',
    );
  });

  it('entrar, na própria página de entrar, não manda a página como destino', async () => {
    const options = harness({
      check: { kind: 'signed-out' },
      path: '/entrar?erro=negado',
    });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('expired'));

    act(() => result.current.signIn?.());

    expect(options.navigate).toHaveBeenCalledWith('/auth/login');
  });

  it('recarregar navega para o endereço atual', async () => {
    const options = harness({ check: SIGNED_IN, path: '/quadro?card=1' });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.reload());

    expect(options.navigate).toHaveBeenCalledWith('/quadro?card=1');
  });

  it('sair encerra a sessão no BFF e navega para o endereço de sair do provedor', async () => {
    const options = harness({ check: SIGNED_IN });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.signOut?.());

    await waitFor(() =>
      expect(options.navigate).toHaveBeenCalledWith(
        'https://idp.example/logout',
      ),
    );
    expect(options.api.end).toHaveBeenCalledOnce();
  });

  it('sair, sem resposta do BFF, volta para a página de entrar', async () => {
    const options = harness({ check: SIGNED_IN, logoutUrl: null });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.signOut?.());

    await waitFor(() =>
      expect(options.navigate).toHaveBeenCalledWith('/entrar'),
    );
  });
});
