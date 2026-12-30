import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import type { Session, WorkspaceAccess } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import { ToastProvider } from '@/shared/ui/toast';

import { WorkspaceDialog } from './workspace-dialog';

const navigation = vi.hoisted(() => ({ push: vi.fn() }));
const report = vi.hoisted(() => ({ scriptError: vi.fn() }));

vi.mock('@/shared/api/client-events', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/shared/api/client-events')>()),
  reportScriptError: report.scriptError,
}));

vi.mock('next/navigation', () => ({
  usePathname: () => '/quadro',
  useRouter: () => ({ push: navigation.push }),
}));

const SALES: WorkspaceAccess = { id: 'w-v', name: 'Vendas', permissions: [] };
const LEGAL: WorkspaceAccess = { id: 'w-j', name: 'Jurídico', permissions: [] };

const SESSION: Session = {
  status: 'ready',
  user: { displayName: 'Ana', personId: 'p-ana' },
  permissions: new Set(),
  workspaces: [SALES, LEGAL],
  activeWorkspace: SALES,
  reload: () => undefined,
};

function answering(status: number) {
  const fetchMock = vi.fn<typeof fetch>(
    async () => new Response(null, { status }),
  );
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function switchToLegal(): void {
  render(
    <ToastProvider>
      <SessionProvider value={SESSION}>
        <SwitchGuardProvider>
          <WorkspaceDialog onClose={() => undefined} />
        </SwitchGuardProvider>
      </SessionProvider>
    </ToastProvider>,
  );
  fireEvent.click(screen.getByRole('button', { name: 'Jurídico' }));
}

function writesOf(fetchMock: ReturnType<typeof answering>) {
  return fetchMock.mock.calls
    .filter(([, init]) => init?.method === 'PUT')
    .map(([url, init]) => ({
      url,
      key: new Headers(init?.headers).get('Idempotency-Key'),
    }));
}

beforeEach(() => {
  navigation.push.mockReset();
  report.scriptError.mockReset();
  window.history.replaceState(null, '', '/quadro?espaco=w-v');
});

afterEach(() => {
  vi.unstubAllGlobals();
  window.history.replaceState(null, '', '/');
});

describe('WorkspaceDialog: o último espaço da conta', () => {
  it('grava na conta o espaço escolhido, com a chave', async () => {
    const fetchMock = answering(204);

    switchToLegal();

    await waitFor(() => expect(writesOf(fetchMock)).toHaveLength(1));
    const [write] = writesOf(fetchMock);
    expect(write.url).toBe('/access/me/recent-workspaces/w-j');
    expect(write.key).toBeTruthy();
    expect(navigation.push).toHaveBeenCalledWith('/quadro?espaco=w-j');
  });

  it('quando a gravação falha, troca do mesmo jeito e avisa na tela', async () => {
    answering(503);

    switchToLegal();

    expect(
      await screen.findByText(/não foi possível guardar .*espaço/i),
    ).toBeTruthy();
    expect(navigation.push).toHaveBeenCalledWith('/quadro?espaco=w-j');
  });

  it('a recusa do servidor vai no relato do navegador, com o nome da falha', async () => {
    answering(503);

    switchToLegal();

    await waitFor(() =>
      expect(report.scriptError).toHaveBeenCalledWith({
        name: 'RecentWorkspaceNotSaved',
      }),
    );
    expect(report.scriptError).toHaveBeenCalledTimes(1);
  });

  it('o pedido sem resposta não é relatado de novo: o cliente HTTP já o relata', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>(async () => {
        throw new TypeError('Failed to fetch');
      }),
    );

    switchToLegal();

    await screen.findByText(/não foi possível guardar .*espaço/i);
    expect(report.scriptError).not.toHaveBeenCalled();
  });
});
