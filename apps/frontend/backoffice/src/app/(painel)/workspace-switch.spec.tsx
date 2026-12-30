import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { type ReactNode, useState } from 'react';

import { FakeAppConfigProvider } from '@/core/config/app-config-fake';
import type { WorkspaceAccess } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { DefaultLayout } from '@/layout/default-layout';
import { createPanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { SessionApi } from '@/shared/api/session-api';
import { useBffSession } from '@/shared/hooks/use-bff-session';
import { ToastProvider } from '@/shared/ui/toast';

import { ConnectionsScreen } from './administracao/conexoes/connections-screen';
import { IntegrationsScreen } from './administracao/integracoes/integrations-screen';
import { PartnersScreen } from './administracao/parceiros/partners-screen';
import { sampleDocument } from './processos/document-payload';
import { RunsView } from './processos/execucao/runs-view';
import { IncidentList } from './processos/intervencoes/incident-list';
import { fakeMigrationApi } from './processos/migracoes/migration-test-kit';
import { MigrationWizard } from './processos/migracoes/migration-wizard';
import { sampleProcess } from './processos/model/sample-process';
import { ProcessWorkspace } from './processos/process-workspace';
import { TaskInbox } from './processos/tarefas/task-inbox';
import { AutomationsScreen } from './quadro/automacoes/automations-screen';
import { BoardWorkspace } from './quadro/board-workspace';
import { serviceWith } from './quadro/service-screen-test-kit';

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

const LEGAL: WorkspaceAccess = { id: 'w-1', name: 'Jurídico', permissions: [] };
const SALES: WorkspaceAccess = { id: 'w-2', name: 'Vendas', permissions: [] };

const SESSION_API: SessionApi = {
  current: async () => ({
    kind: 'signed-in',
    user: { displayName: 'Ana', personId: 'person-1' },
    access: { platformAdmin: true, workspaces: [LEGAL, SALES] },
  }),
  end: async () => undefined,
};

/** Tudo o que o painel pediu ao BFF, por requisição ou pelo canal de tempo real. */
const requests: string[] = [];
const openChannels = new Set<string>();

class FakeEventSource {
  static readonly CLOSED = 2;
  readonly readyState = 0;
  private readonly url: string;

  constructor(url: string) {
    this.url = url;
    requests.push(url);
    openChannels.add(url);
  }

  addEventListener(): void {}

  removeEventListener(): void {}

  close(): void {
    openChannels.delete(this.url);
  }
}

class IdleObserver {
  observe(): void {}

  unobserve(): void {}

  disconnect(): void {}
}

async function fakeBff(input: RequestInfo | URL, init?: RequestInit) {
  requests.push(`${String(input)} ${String(init?.body ?? '')}`);
  return new Response(JSON.stringify({ items: [] }), { status: 200 });
}

function BffSession({ children }: Readonly<{ children: ReactNode }>) {
  const [options] = useState(() => ({
    api: SESSION_API,
    navigate: () => undefined,
    currentPath: () => `${window.location.pathname}${window.location.search}`,
  }));
  return (
    <SessionProvider value={useBffSession(options)}>{children}</SessionProvider>
  );
}

function renderPanel(content: ReactNode): void {
  render(
    <FakeAppConfigProvider>
      <ToastProvider>
        <BffSession>
          <DefaultLayout>{content}</DefaultLayout>
        </BffSession>
      </ToastProvider>
    </FakeAppConfigProvider>,
  );
}

async function choosePlan(): Promise<void> {
  const fields = [
    ['Processo', 'p-old'],
    ['Versão de origem', '1'],
    ['Versão de destino', '2'],
  ];
  for (const [label, value] of fields) {
    fireEvent.change(await screen.findByLabelText(label), {
      target: { value },
    });
  }
  fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));
}

async function settle(): Promise<void> {
  await act(() => new Promise((resolve) => setTimeout(resolve, 100)));
}

async function addCard(title: string): Promise<void> {
  const lane = await screen.findByRole('region', { name: 'A fazer' });
  const open = within(lane).queryByRole('button', { name: 'Adicionar card' });
  if (open) {
    fireEvent.click(open);
  }
  const input = within(lane).getByRole('textbox', {
    name: 'Título do novo card em A fazer',
  });
  fireEvent.change(input, { target: { value: title } });
  await act(async () => {
    fireEvent.submit(input);
  });
}

async function switchToSales(): Promise<void> {
  fireEvent.click(
    screen.getByRole('button', { name: 'Abrir o menu do usuário' }),
  );
  fireEvent.click(screen.getByRole('button', { name: 'Trocar de espaço' }));
  const list = screen.getByRole('list', { name: 'Espaços de trabalho' });
  await act(async () => {
    fireEvent.click(within(list).getByRole('button', { name: 'Vendas' }));
  });
}

function requestsOf(fragment: string): readonly string[] {
  return requests.filter((request) => request.includes(fragment));
}

interface ScreenCase {
  readonly name: string;
  readonly path: string;
  readonly content: ReactNode;
  /** O que o endereço pede do espaço anterior e a tela lê antes da troca. */
  readonly oldId?: string;
}

const SCREENS: readonly ScreenCase[] = [
  {
    name: 'Quadro',
    path: '/quadro?quadro=b-old&card=CP-old',
    content: <BoardWorkspace />,
  },
  {
    name: 'Automações',
    path: '/quadro/automacoes?quadro=b-old',
    content: <AutomationsScreen />,
    oldId: 'b-old',
  },
  {
    name: 'Processos',
    path: '/processos?processo=p-old',
    content: <ProcessWorkspace sample={sampleProcess} />,
  },
  {
    name: 'Execuções',
    path: '/processos/execucao?run=run-old',
    content: <RunsView />,
    oldId: 'run-old',
  },
  { name: 'Tarefas', path: '/processos/tarefas?', content: <TaskInbox /> },
  {
    name: 'Intervenções',
    path: '/processos/intervencoes?',
    content: <IncidentList />,
  },
  {
    name: 'Migrações',
    path: '/processos/migracoes?',
    content: <MigrationWizard />,
  },
  {
    name: 'Conexões',
    path: '/administracao/conexoes?',
    content: <ConnectionsScreen />,
  },
  {
    name: 'Integrações',
    path: '/administracao/integracoes?',
    content: <IntegrationsScreen />,
  },
  {
    name: 'Parceiros',
    path: '/administracao/parceiros?',
    content: <PartnersScreen />,
  },
];

describe('troca de espaço em cada tela', () => {
  const { pushState, replaceState } = window.history;

  beforeEach(() => {
    requests.length = 0;
    openChannels.clear();
    window.sessionStorage.clear();
    window.localStorage.clear();
    window.history.pushState = function (...args) {
      pushState.apply(this, args);
      address.notify();
    };
    window.history.replaceState = function (...args) {
      replaceState.apply(this, args);
      address.notify();
    };
    vi.stubGlobal('fetch', vi.fn(fakeBff));
    vi.stubGlobal('EventSource', FakeEventSource);
    vi.stubGlobal('ResizeObserver', IdleObserver);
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

  it.each(SCREENS)(
    '$name: depois da troca, nada sai com o espaço anterior nem com o que era dele',
    async ({ path, content, oldId }) => {
      window.history.replaceState(null, '', `${path}&espaco=w-1`);
      await act(async () => {
        renderPanel(content);
      });
      await waitFor(() => expect(requestsOf('/w-1')).not.toEqual([]));
      await settle();
      if (oldId) {
        expect(requestsOf(oldId)).not.toEqual([]);
      }
      requests.length = 0;

      await switchToSales();
      await waitFor(() => expect(requestsOf('/w-2')).not.toEqual([]));
      await settle();

      expect(requests.filter((sent) => /w-1|-old/.test(sent))).toEqual([]);
      expect([...openChannels].filter((url) => url.includes('/w-1'))).toEqual(
        [],
      );
      expect(window.location.search).not.toMatch(/w-1|-old/);
    },
    20_000,
  );

  it('Migrações: o processo, as versões e o plano em andamento não passam para o espaço novo', async () => {
    const document = sampleDocument(sampleProcess);
    const processes = fakeProcessApi([
      { id: 'p-old', name: 'Compras', document, versions: [{}, {}] },
    ]);
    const listVersions = vi.spyOn(processes, 'listVersions');
    const migrations = fakeMigrationApi();
    window.history.replaceState(null, '', '/processos/migracoes?espaco=w-1');
    await act(async () => {
      renderPanel(
        <PanelApiProvider
          value={{ ...createPanelApi(), processes, migrations }}
        >
          <MigrationWizard />
        </PanelApiProvider>,
      );
    });
    await choosePlan();
    await waitFor(() => expect(migrations.createPlan).toHaveBeenCalledTimes(1));
    listVersions.mockClear();

    await switchToSales();
    await settle();

    expect(await screen.findByLabelText('Processo')).toHaveProperty(
      'value',
      '',
    );
    expect(screen.queryByLabelText('Versão de origem')).toBeNull();
    expect(listVersions).not.toHaveBeenCalled();
    expect(migrations.createPlan).toHaveBeenCalledTimes(1);
  }, 20_000);

  it('Quadro: "Trocar sem salvar" descarta o que não saiu; o envio em andamento termina', async () => {
    const service = serviceWith({
      id: 'b-1',
      name: 'Quadro principal',
      codePrefix: 'QD',
      columns: [{ id: 'c-1', name: 'A fazer' }],
    });
    const createCard = service.cards.createCard.bind(service.cards);
    let release: () => void = () => undefined;
    const held = new Promise<void>((resolve) => {
      release = resolve;
    });
    const sent = vi
      .spyOn(service.cards, 'createCard')
      .mockImplementationOnce(async (...args) => {
        await held;
        return createCard(...args);
      });
    window.history.replaceState(null, '', '/quadro?espaco=w-1');
    await act(async () => {
      renderPanel(
        <PanelApiProvider
          value={{
            ...createPanelApi(),
            board: service.board,
            cards: service.cards,
          }}
        >
          <BoardWorkspace />
        </PanelApiProvider>,
      );
    });
    for (const title of ['Primeiro', 'Segundo', 'Terceiro']) {
      await addCard(title);
    }
    expect(sent).toHaveBeenCalledTimes(1);

    await switchToSales();
    fireEvent.click(screen.getByRole('button', { name: 'Trocar sem salvar' }));
    await act(async () => release());
    await settle();

    expect(sent).toHaveBeenCalledTimes(1);
  }, 20_000);
});
