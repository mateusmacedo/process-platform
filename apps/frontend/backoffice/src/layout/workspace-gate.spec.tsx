import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { useRouter } from 'next/navigation';
import { type ReactNode, useEffect, useState } from 'react';

import { FakeAppConfigProvider } from '@/core/config/app-config-fake';
import {
  TAB_OWNER_STORAGE_KEY,
  TAB_WORKSPACE_STORAGE_KEY,
} from '@/core/session/active-workspace';
import type { WorkspaceAccess } from '@/core/session/session';
import { SessionProvider, useSession } from '@/core/session/session-context';
import { createPanelApi } from '@/shared/api/panel-api';
import type { SessionApi } from '@/shared/api/session-api';
import { useBffSession } from '@/shared/hooks/use-bff-session';

import { DefaultLayout } from './default-layout';

const address = vi.hoisted(() => {
  const listeners = new Set<() => void>();
  return {
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
    notify: () => {
      for (const listener of listeners) {
        listener();
      }
    },
  };
});

vi.mock('next/navigation', async () => {
  const { useMemo, useSyncExternalStore } = await import('react');
  const router = {
    push: (url: string) => window.history.pushState(null, '', url),
    replace: (url: string) => window.history.replaceState(null, '', url),
  };
  return {
    useRouter: () => router,
    usePathname: () =>
      useSyncExternalStore(address.subscribe, () => window.location.pathname),
    useSearchParams: () => {
      const search = useSyncExternalStore(
        address.subscribe,
        () => window.location.search,
      );
      return useMemo(() => new URLSearchParams(search), [search]);
    },
  };
});

const PERMISSIONS = ['boards:read'];
const LEGAL: WorkspaceAccess = {
  id: 'w-1',
  name: 'Jurídico',
  permissions: PERMISSIONS,
};
const SALES: WorkspaceAccess = {
  id: 'w-2',
  name: 'Vendas',
  permissions: PERMISSIONS,
};

function seedTab(workspaceId: string): void {
  window.sessionStorage.setItem(TAB_WORKSPACE_STORAGE_KEY, workspaceId);
  window.sessionStorage.setItem(TAB_OWNER_STORAGE_KEY, 'p-ana');
}

function sessionApiWith(
  ...reads: readonly (readonly WorkspaceAccess[])[]
): SessionApi {
  const pending = [...reads];
  return {
    current: vi.fn(async () => ({
      kind: 'signed-in' as const,
      user: { displayName: 'Ana', personId: 'p-ana' },
      access: {
        platformAdmin: false,
        workspaces: pending.length > 1 ? (pending.shift() ?? []) : pending[0],
      },
    })),
    end: vi.fn(async () => undefined),
  };
}

interface BffProps {
  readonly api: SessionApi;
  readonly children: ReactNode;
}

function BffSession({ api, children }: Readonly<BffProps>) {
  const [options] = useState(() => ({
    api,
    navigate: () => undefined,
    currentPath: () => `${window.location.pathname}${window.location.search}`,
  }));
  return (
    <SessionProvider value={useBffSession(options)}>{children}</SessionProvider>
  );
}

/** Cada montagem de uma tela: o espaço que ela viu e o que o endereço pedia naquele instante. */
const mounts: string[] = [];

function Screen() {
  const { activeWorkspace } = useSession();
  const router = useRouter();
  useEffect(() => {
    mounts.push(`${activeWorkspace?.id} ${window.location.search}`);
  }, [activeWorkspace?.id]);
  return (
    <button
      onClick={() => router.push('/quadro?quadro=b-2&espaco=w-2')}
      type="button"
    >
      Abrir link de Vendas
    </button>
  );
}

interface Opening {
  readonly path: string;
  readonly api?: SessionApi;
  readonly children?: ReactNode;
}

async function open({ path, api, children }: Opening): Promise<void> {
  window.history.replaceState(null, '', path);
  await act(async () => {
    render(
      <FakeAppConfigProvider>
        <BffSession api={api ?? sessionApiWith([LEGAL, SALES])}>
          <DefaultLayout>{children ?? <Screen />}</DefaultLayout>
        </BffSession>
      </FakeAppConfigProvider>,
    );
  });
}

function currentPath(): string {
  return `${window.location.pathname}${window.location.search}`;
}

function footer(): HTMLElement {
  return screen.getByRole('contentinfo');
}

function switchThroughMenu(name: string): void {
  fireEvent.click(
    screen.getByRole('button', { name: 'Abrir o menu do usuário' }),
  );
  fireEvent.click(screen.getByRole('button', { name: 'Trocar de espaço' }));
  const list = screen.getByRole('list', { name: 'Espaços de trabalho' });
  fireEvent.click(within(list).getByRole('button', { name }));
}

const REFUSAL = {
  name: 'Você não tem acesso a este espaço de trabalho',
};
const LOSS = /O espaço de trabalho que você usava não está mais disponível/;

describe('WorkspaceGate no shell do painel', () => {
  const { pushState, replaceState } = window.history;

  beforeEach(() => {
    mounts.length = 0;
    window.sessionStorage.clear();
    window.history.pushState = function (...args) {
      pushState.apply(this, args);
      address.notify();
    };
    window.history.replaceState = function (...args) {
      replaceState.apply(this, args);
      address.notify();
    };
    vi.stubGlobal('matchMedia', () => ({
      matches: false,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
    }));
  });

  afterEach(() => {
    window.history.pushState = pushState;
    window.history.replaceState = replaceState;
    window.history.replaceState(null, '', '/');
    vi.unstubAllGlobals();
  });

  it('leva o espaço em uso ao endereço que não o tem e o mostra no rodapé', async () => {
    await open({ path: '/quadro?quadro=b-1' });

    await waitFor(() =>
      expect(currentPath()).toBe('/quadro?quadro=b-1&espaco=w-1'),
    );
    expect(within(footer()).getByText('Espaço: Jurídico')).toBeTruthy();
  });

  it('a troca pelo menu remonta a tela no espaço novo, sem o que era do anterior', async () => {
    await open({ path: '/quadro?quadro=b-1&card=CP-1&espaco=w-1' });
    await screen.findByRole('button', { name: 'Abrir link de Vendas' });
    mounts.length = 0;

    switchThroughMenu('Vendas');

    await waitFor(() => expect(mounts).toEqual(['w-2 ?espaco=w-2']));
    expect(window.sessionStorage.getItem(TAB_OWNER_STORAGE_KEY)).toBe('p-ana');
    expect(currentPath()).toBe('/quadro?espaco=w-2');
    expect(within(footer()).getByText('Espaço: Vendas')).toBeTruthy();
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-2',
    );
  });

  it('um link de outro espaço troca antes de qualquer tela montar', async () => {
    await open({ path: '/quadro?quadro=b-1&espaco=w-1' });
    const link = await screen.findByRole('button', {
      name: 'Abrir link de Vendas',
    });
    mounts.length = 0;

    fireEvent.click(link);

    await waitFor(() => expect(mounts).toEqual(['w-2 ?quadro=b-2&espaco=w-2']));
    expect(within(footer()).getByText('Espaço: Vendas')).toBeTruthy();
  });

  it('o endereço de outro espaço alcançável abre nele, mesmo com a aba em outro', async () => {
    seedTab('w-1');

    await open({ path: '/quadro?espaco=w-2' });

    await waitFor(() => expect(mounts).toEqual(['w-2 ?espaco=w-2']));
  });

  it('recusa o espaço alheio sem montar a tela nem mostrar o id ou o nome dele', async () => {
    await open({ path: '/quadro?quadro=b-9&espaco=w-alheio' });

    expect(await screen.findByRole('heading', REFUSAL)).toBeTruthy();
    expect(mounts).toEqual([]);
    expect(document.body.textContent).not.toContain('w-alheio');
    expect(screen.queryByText(LOSS)).toBeNull();
  });

  it('da recusa, escolher o espaço em uso abre a tela nele', async () => {
    await open({ path: '/quadro?espaco=w-alheio' });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Escolher outro espaço' }),
    );
    fireEvent.click(screen.getByRole('button', { name: /Jurídico/ }));

    await waitFor(() => expect(mounts).toEqual(['w-1 ?espaco=w-1']));
    expect(screen.queryByRole('heading', REFUSAL)).toBeNull();
  });

  it('quando o espaço da aba se perdeu, vai à raiz da seção no que ficou e avisa', async () => {
    seedTab('w-fora');

    await open({ path: '/quadro?quadro=b-9&card=X-1&espaco=w-fora' });

    await waitFor(() => expect(mounts).toEqual(['w-1 ?espaco=w-1']));
    expect(
      screen.getByText(
        'O espaço de trabalho que você usava não está mais disponível. Você está em Jurídico.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('heading', REFUSAL)).toBeNull();
  });

  it('o aviso de perda some quando dispensado', async () => {
    seedTab('w-fora');
    await open({ path: '/quadro' });
    await screen.findByText(LOSS);

    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));

    await waitFor(() => expect(screen.queryByText(LOSS)).toBeNull());
  });

  it('um 403 do espaço ativo relê a sessão e, sem acesso, abre o próximo', async () => {
    const api = createPanelApi({
      fetch: async () => new Response('{}', { status: 403 }),
    });
    const session = sessionApiWith([LEGAL, SALES], [SALES]);
    await open({
      path: '/quadro?quadro=b-1&card=CP-1&espaco=w-1',
      api: session,
    });
    await screen.findByRole('button', { name: 'Abrir link de Vendas' });
    mounts.length = 0;

    await act(async () => {
      await api.board.listBoards({ workspaceId: 'w-1' });
    });

    await waitFor(() => expect(mounts).toEqual(['w-2 ?espaco=w-2']));
    expect(screen.getByText(LOSS)).toBeTruthy();
    expect(session.current).toHaveBeenCalledTimes(2);
  });

  it('a recusa persiste nas telas sem espaço, sem gravar na aba, até a pessoa escolher', async () => {
    seedTab('w-2');
    await open({ path: '/quadro?espaco=w-alheio' });
    await screen.findByRole('heading', REFUSAL);

    await act(async () => window.history.pushState(null, '', '/perfil'));

    expect(screen.queryByRole('heading', REFUSAL)).toBeNull();
    expect(currentPath()).toBe('/perfil');
    expect(
      within(footer()).getByText('Nenhum espaço de trabalho aberto'),
    ).toBeTruthy();
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-2',
    );

    await act(async () => window.history.pushState(null, '', '/quadro'));

    expect(screen.getByRole('heading', REFUSAL)).toBeTruthy();
    expect(currentPath()).toBe('/quadro');
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-2',
    );
  });

  it('a recusa de um link para espaço alheio também persiste nas telas sem espaço', async () => {
    await open({ path: '/quadro?espaco=w-1' });
    await screen.findByRole('button', { name: 'Abrir link de Vendas' });

    await act(async () =>
      window.history.pushState(null, '', '/quadro?espaco=w-alheio'),
    );
    await act(async () => window.history.pushState(null, '', '/perfil'));

    expect(currentPath()).toBe('/perfil');
    expect(
      within(footer()).getByText('Nenhum espaço de trabalho aberto'),
    ).toBeTruthy();
  });

  it('a recusa que entra sem recarga recebe o foco', async () => {
    await open({ path: '/quadro?espaco=w-1' });
    await screen.findByRole('button', { name: 'Abrir link de Vendas' });

    await act(async () =>
      window.history.pushState(null, '', '/quadro?espaco=w-alheio'),
    );

    const heading = screen.getByRole('heading', REFUSAL);
    await waitFor(() => {
      expect(document.activeElement).not.toBe(document.body);
      expect(document.activeElement?.contains(heading)).toBe(true);
    });
  });

  it('depois da escolha feita na recusa, o foco não fica perdido no corpo da página', async () => {
    await open({ path: '/quadro?espaco=w-alheio' });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Escolher outro espaço' }),
    );

    fireEvent.click(screen.getByRole('button', { name: /Vendas/ }));

    await waitFor(() => expect(mounts).toEqual(['w-2 ?espaco=w-2']));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    await waitFor(() => expect(document.activeElement).not.toBe(document.body));
  });

  it('voltar ao espaço que se perdeu leva à recusa, com a explicação', async () => {
    seedTab('w-fora');
    await open({ path: '/quadro?espaco=w-fora' });
    await waitFor(() => expect(mounts).toEqual(['w-1 ?espaco=w-1']));
    fireEvent.click(screen.getByRole('button', { name: /^(Fechar|Close)$/ }));
    await waitFor(() => expect(screen.queryByText(LOSS)).toBeNull());

    await act(async () =>
      window.history.pushState(null, '', '/quadro?espaco=w-fora'),
    );

    expect(screen.getByRole('heading', REFUSAL)).toBeTruthy();
    expect(currentPath()).toBe('/quadro?espaco=w-fora');
  });
});
