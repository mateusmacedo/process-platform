import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { useSyncExternalStore } from 'react';

import { BffSessionProvider } from '@/app/bff-session-provider';
import { FakeAppConfigProvider } from '@/core/config/app-config-fake';
import { installHistoryPosition } from '@/core/session/history-position';
import { useSession } from '@/core/session/session-context';
import { createHttpClient } from '@/shared/api/http-client';
import { createSessionApi } from '@/shared/api/session-api';
import { ToastProvider } from '@/shared/ui/toast';

import { DefaultLayout } from './default-layout';

const NAVIGATED = 'test:navigated';
const NOT_SAVED = /não foi possível guardar .*espaço/i;

const report = vi.hoisted(() => ({ scriptError: vi.fn() }));

vi.mock('@/shared/api/client-events', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/shared/api/client-events')>()),
  reportScriptError: report.scriptError,
}));

vi.mock('next/navigation', () => ({
  usePathname: () => useAddress().pathname,
  useSearchParams: () => new URLSearchParams(useAddress().search),
  useRouter: () => ({ push: goTo, replace: goTo, prefetch: () => undefined }),
}));

function subscribeToAddress(listener: () => void): () => void {
  window.addEventListener('popstate', listener);
  window.addEventListener(NAVIGATED, listener);
  return () => {
    window.removeEventListener('popstate', listener);
    window.removeEventListener(NAVIGATED, listener);
  };
}

/** O endereço como o roteador do Next o entrega: a tela desenha de novo quando ele muda. */
function useAddress(): URL {
  const href = useSyncExternalStore(
    subscribeToAddress,
    () => window.location.href,
  );
  return new URL(href);
}

function goTo(address: string): void {
  window.history.pushState(null, '', address);
  window.dispatchEvent(new Event(NAVIGATED));
}

const WORKSPACES = [
  { id: 'w-v', name: 'Vendas', permissions: [] },
  { id: 'w-j', name: 'Jurídico', permissions: [] },
];

interface Panel {
  readonly address: string;
  /** O último espaço guardado na conta. */
  readonly recent: string;
  readonly writeStatus?: number;
  /** Segura a resposta da gravação até o teste a soltar. */
  readonly writeGate?: Promise<void>;
}

const ANA = { displayName: 'Ana', personId: 'p-ana' };
const BIA = { displayName: 'Bia', personId: 'p-bia' };

/** Uma tela com preenchimento, que pede a releitura da sessão como um pedido recusado faria. */
function DraftPage() {
  const { recheck } = useSession();
  return (
    <>
      <p>Conteúdo da página</p>
      <input aria-label="Rascunho" />
      <button type="button" onClick={() => recheck?.()}>
        Reler a sessão
      </button>
    </>
  );
}

function json(body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  });
}

function stubBff({ recent, writeStatus = 204, writeGate }: Panel) {
  let signedIn = { user: ANA, recentWorkspaceIds: [recent] };
  let reads = 0;
  const fetchMock = vi.fn<typeof fetch>(async (input, init) => {
    if (init?.method === 'PUT') {
      await writeGate;
      return new Response(null, { status: writeStatus });
    }
    if (String(input).includes('/auth/session')) {
      reads += 1;
      return json({
        ...signedIn,
        platformAdmin: false,
        workspaces: WORKSPACES,
      });
    }
    return new Response('{}', { status: 404 });
  });
  vi.stubGlobal('fetch', fetchMock);
  const saved = () =>
    fetchMock.mock.calls
      .filter(([, init]) => init?.method === 'PUT')
      .map(([url]) => String(url).split('/recent-workspaces/')[1]);
  const signInAs = (next: typeof signedIn) => {
    signedIn = next;
  };
  const sessionReads = () => reads;
  return { fetchMock, saved, signInAs, sessionReads };
}

async function openPanel(panel: Panel) {
  window.history.replaceState(null, '', panel.address);
  const bff = stubBff(panel);
  const api = createSessionApi(
    createHttpClient({ baseUrl: '', fetch: bff.fetchMock }),
  );
  await act(async () => {
    render(
      <FakeAppConfigProvider>
        <BffSessionProvider api={api}>
          <ToastProvider>
            <DefaultLayout>
              <DraftPage />
            </DefaultLayout>
          </ToastProvider>
        </BffSessionProvider>
      </FakeAppConfigProvider>,
    );
  });
  await screen.findByText('Conteúdo da página');
  return bff;
}

/** WHY: a ausência de um pedido só vale depois de os efeitos e as promessas em andamento assentarem. */
async function settle(): Promise<void> {
  await act(() => new Promise((resolve) => setTimeout(resolve, 100)));
}

async function rereadSession(bff: ReturnType<typeof stubBff>): Promise<void> {
  const before = bff.sessionReads();
  fireEvent.click(screen.getByRole('button', { name: 'Reler a sessão' }));
  await waitFor(() => expect(bff.sessionReads()).toBeGreaterThan(before));
  await settle();
}

function typeDraft(text: string): void {
  fireEvent.change(screen.getByRole('textbox', { name: 'Rascunho' }), {
    target: { value: text },
  });
}

function draft(): string {
  return screen.getByRole<HTMLInputElement>('textbox', { name: 'Rascunho' })
    .value;
}

async function follow(address: string, name: string): Promise<void> {
  act(() => goTo(address));
  await arrived(name);
}

async function arrived(name: string): Promise<void> {
  await waitFor(() =>
    expect(window.location.search).toContain(`espaco=${name}`),
  );
  await screen.findByText('Conteúdo da página');
  await settle();
}

const AT_SALES: Panel = { address: '/?espaco=w-v', recent: 'w-v' };

beforeAll(() => {
  installHistoryPosition();
});

beforeEach(() => {
  window.sessionStorage.clear();
  report.scriptError.mockReset();
  vi.stubGlobal('matchMedia', () => ({
    matches: false,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
  }));
});

afterEach(() => {
  vi.unstubAllGlobals();
  window.history.replaceState(null, '', '/');
});

describe('o último espaço usado: toda mudança do espaço ativo', () => {
  it('por link, grava o espaço novo uma vez', async () => {
    const { saved } = await openPanel(AT_SALES);

    await follow('/?espaco=w-j', 'w-j');

    expect(saved()).toEqual(['w-j']);
  });

  it('por voltar e avançar, grava uma vez a cada mudança', async () => {
    const { saved } = await openPanel(AT_SALES);
    await follow('/?espaco=w-j', 'w-j');

    act(() => window.history.back());
    await arrived('w-v');
    act(() => window.history.forward());
    await arrived('w-j');

    expect(saved()).toEqual(['w-j', 'w-v', 'w-j']);
  });

  it('em trocas seguidas, a gravação nova espera a anterior terminar', async () => {
    const { promise: writeGate, resolve: answer } =
      Promise.withResolvers<void>();
    const { saved } = await openPanel({ ...AT_SALES, writeGate });

    await follow('/?espaco=w-j', 'w-j');
    await follow('/?espaco=w-v', 'w-v');
    expect(saved()).toEqual(['w-j']);

    answer();
    await waitFor(() => expect(saved()).toEqual(['w-j', 'w-v']));
  });

  it('abrindo o painel por um link de outro espaço, grava esse espaço', async () => {
    const { saved } = await openPanel({
      address: '/?espaco=w-j',
      recent: 'w-v',
    });
    await settle();

    expect(saved()).toEqual(['w-j']);
  });

  it('pelo diálogo de troca, grava uma vez só', async () => {
    const { saved } = await openPanel(AT_SALES);
    fireEvent.click(
      screen.getByRole('button', { name: 'Abrir o menu do usuário' }),
    );
    fireEvent.click(await screen.findByText(/trocar de espaço/i));
    const dialog = await screen.findByRole('dialog');

    fireEvent.click(within(dialog).getByRole('button', { name: 'Jurídico' }));
    await arrived('w-j');

    expect(saved()).toEqual(['w-j']);
  });

  it.each([
    ['com o espaço no endereço', '/?espaco=w-v'],
    ['sem o espaço no endereço', '/'],
  ])(
    'reabrindo no espaço que já é o último, %s, não grava',
    async (_caso, address) => {
      const { saved } = await openPanel({ address, recent: 'w-v' });
      await settle();

      expect(saved()).toEqual([]);
    },
  );

  it('a falha na troca por link vai só no relato, sem aviso na tela', async () => {
    await openPanel({ ...AT_SALES, writeStatus: 503 });

    await follow('/?espaco=w-j', 'w-j');

    expect(report.scriptError).toHaveBeenCalledWith({
      name: 'RecentWorkspaceNotSaved',
    });
    expect(screen.queryByText(NOT_SAVED)).toBeNull();
  });
});

describe('outra pessoa entra na mesma aba, no mesmo espaço', () => {
  it('as telas remontam e o que a anterior digitou some', async () => {
    const bff = await openPanel(AT_SALES);
    typeDraft('rascunho da Ana');

    bff.signInAs({ user: BIA, recentWorkspaceIds: ['w-v'] });
    await rereadSession(bff);

    await waitFor(() => expect(draft()).toBe(''));
  });

  it('grava o último espaço da pessoa que entrou', async () => {
    const bff = await openPanel({ address: '/?espaco=w-j', recent: 'w-j' });
    await follow('/?espaco=w-v', 'w-v');

    bff.signInAs({ user: BIA, recentWorkspaceIds: ['w-j'] });
    await rereadSession(bff);

    expect(bff.saved()).toEqual(['w-v', 'w-v']);
  });

  it('a releitura da mesma pessoa mantém o que ela digitou', async () => {
    const bff = await openPanel(AT_SALES);
    typeDraft('rascunho da Ana');

    await rereadSession(bff);

    expect(draft()).toBe('rascunho da Ana');
  });
});
