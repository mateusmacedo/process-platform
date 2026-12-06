import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { Activity, type ReactElement } from 'react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import { BoardWorkspace } from './board-workspace';
import { sampleLanes } from './model/sample-board';
import {
  type BoardSeed,
  createFakeBoardService,
  type FakeBoardService,
} from './store/board-service-test-kit';

interface SessionParams {
  readonly permissions?: readonly string[];
  /** Sem ele, a sessão não tem workspace ativo. */
  readonly workspaceId?: string | null;
}

function sessionWith(params: SessionParams = {}): Session {
  const permissions = params.permissions ?? ['boards:read', 'boards:create'];
  const workspaceId =
    params.workspaceId === undefined ? 'w-1' : params.workspaceId;
  const workspace = workspaceId
    ? { id: workspaceId, name: 'Operações', permissions }
    : undefined;
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(permissions),
    workspaces: workspace ? [workspace] : [],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

interface TreeParams {
  readonly service: FakeBoardService;
  readonly session?: Session;
  /** Sem ela, as pessoas do `access` do painel. */
  readonly withPeople?: boolean;
  /** A pessoa está na tela do quadro; fora dela, a tela continua viva em segundo plano. */
  readonly visible?: boolean;
}

function workspaceTree(params: TreeParams): ReactElement {
  const { service, session = sessionWith(), withPeople = true } = params;
  const panelApi: PanelApi = {
    boards: {} as never,
    board: service.board,
    cards: service.cards,
    processDefinitions: {} as PanelApi['processDefinitions'],
  };
  return (
    <SessionProvider value={session}>
      <PanelApiProvider value={panelApi}>
        <Activity mode={params.visible === false ? 'hidden' : 'visible'}>
          <BoardWorkspace
            sampleLanes={sampleLanes}
            people={withPeople ? service.people : undefined}
          />
        </Activity>
      </PanelApiProvider>
    </SessionProvider>
  );
}

function renderWorkspace(
  service: FakeBoardService,
  session: Session = sessionWith(),
) {
  return render(workspaceTree({ service, session }));
}

/** Deixa o React aplicar o que as respostas do serviço simulado mudaram. */
async function settle(): Promise<void> {
  for (let round = 0; round < 5; round += 1) {
    await act(() => Promise.resolve());
  }
}

const SALES: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  columns: [
    {
      id: 'c-1',
      name: 'A fazer',
      cards: [
        { id: 'x', title: 'Contrato' },
        { id: 'y', title: 'Proposta' },
      ],
    },
    {
      id: 'c-2',
      name: 'Em andamento',
      wip: { limit: 1, strict: true },
      cards: [{ id: 'z', title: 'Reunião' }],
    },
  ],
};

function serviceWith(...boards: readonly BoardSeed[]): FakeBoardService {
  const service = createFakeBoardService();
  for (const board of boards) {
    service.seed(board);
  }
  return service;
}

function lane(name: string): HTMLElement {
  return screen.getByRole('region', { name });
}

function cardTitles(laneName: string): string[] {
  return within(lane(laneName))
    .queryAllByRole('heading', { level: 3 })
    .map((heading) => heading.textContent ?? '');
}

function openCard(title: string): HTMLElement {
  fireEvent.click(screen.getByRole('button', { name: title }));
  return screen.getByRole('dialog', { name: 'Detalhes do card' });
}

describe('BoardWorkspace com a API ligada', () => {
  afterEach(() => localStorage.clear());

  it('mostra a espera e depois os quadros e os cards que vêm do serviço', async () => {
    renderWorkspace(serviceWith(SALES));
    expect(screen.getByText('Carregando os quadros…')).toBeTruthy();

    await settle();

    expect(
      screen.getByRole('option', { name: 'Vendas', selected: true }),
    ).toBeTruthy();
    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
    expect(lane('Em andamento').querySelector('.badge')?.textContent).toBe(
      '1 de 1 card, coluna cheia',
    );
  });

  it('pede para escolher um espaço quando a sessão não tem workspace ativo', () => {
    renderWorkspace(serviceWith(SALES), sessionWith({ workspaceId: null }));

    expect(
      screen.getByText('Escolha um espaço de trabalho para ver os quadros.'),
    ).toBeTruthy();
  });

  it('mostra o erro da leitura da lista com o texto do code e lê de novo', async () => {
    const service = serviceWith(SALES);
    service.failNext('listBoards', {
      kind: 'server',
      status: 502,
      code: 'board_unavailable',
    });
    renderWorkspace(service);
    await settle();

    expect(
      screen.getByText('Não foi possível carregar os quadros.'),
    ).toBeTruthy();
    expect(
      screen.getByText(BOARD_ERROR_MESSAGES.board_unavailable),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
  });

  it('mostra o erro da leitura do quadro e lê de novo; na volta para a aba, relê o quadro', async () => {
    const service = serviceWith(SALES);
    service.failNext('viewBoard', {
      kind: 'server',
      status: 502,
      code: 'board_unavailable',
    });
    renderWorkspace(service);
    await settle();
    expect(
      screen.getByText('Não foi possível carregar o quadro.'),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await settle();
    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);

    service.editElsewhere('x', 'Contrato revisto');
    await act(async () => {
      window.dispatchEvent(new Event('blur'));
      window.dispatchEvent(new Event('focus'));
    });
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Contrato revisto', 'Proposta']);
  });

  it('no espaço sem quadros, oferece criar e abre o quadro criado', async () => {
    renderWorkspace(serviceWith());
    await settle();
    expect(screen.getByText('Nenhum quadro neste espaço.')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Criar quadro' }));
    const dialog = await screen.findByRole('dialog', { name: 'Novo quadro' });
    fireEvent.change(within(dialog).getByLabelText('Nome do quadro'), {
      target: { value: 'Compras' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Criar' }));
    await settle();

    expect(
      screen.getByRole('option', { name: 'Compras', selected: true }),
    ).toBeTruthy();
    expect(screen.queryByText('Nenhum quadro neste espaço.')).toBeNull();
  });

  it('no espaço sem quadros, não oferece criar a quem não tem boards:create', async () => {
    renderWorkspace(
      serviceWith(),
      sessionWith({ permissions: ['boards:read'] }),
    );
    await settle();

    expect(screen.getByText('Nenhum quadro neste espaço.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Criar quadro' })).toBeNull();
  });

  it('lê os cards da coluna aos poucos, com "Carregar mais"', async () => {
    const service = serviceWith(SALES);
    service.pageSize = 1;
    renderWorkspace(service);
    await settle();
    expect(cardTitles('A fazer')).toEqual(['Contrato']);
    expect(lane('A fazer').querySelector('.badge')?.textContent).toBe(
      '2 cards',
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Carregar mais cards de A fazer' }),
    );
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
    expect(
      screen.queryByRole('button', { name: 'Carregar mais cards de A fazer' }),
    ).toBeNull();
  });

  it('mostra a falha da leitura da coluna e lê de novo pela coluna', async () => {
    const service = serviceWith(SALES);
    service.failNext('listCards', {
      kind: 'server',
      status: 502,
      code: 'board_unavailable',
    });
    renderWorkspace(service);
    await settle();

    const failedLane = screen
      .getAllByRole('alert')
      .find((alert) =>
        alert.textContent?.includes(BOARD_ERROR_MESSAGES.board_unavailable),
      );
    expect(failedLane).toBeTruthy();

    fireEvent.click(
      screen.getByRole('button', { name: /^Tentar de novo os cards de/ }),
    );
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
    expect(cardTitles('Em andamento')).toEqual(['Reunião']);
  });

  it('avisa a recusa do limite rígido com a ocupação lida de novo, e o card continua onde estava', async () => {
    const service = serviceWith({
      ...SALES,
      columns: [
        SALES.columns?.[0] ?? { id: 'c-1', name: 'A fazer' },
        {
          id: 'c-2',
          name: 'Em andamento',
          wip: { limit: 2, strict: true },
          cards: [{ id: 'z', title: 'Reunião' }],
        },
      ],
    });
    renderWorkspace(service);
    await settle();
    await service.cards.createCard({
      workspaceId: 'w-1',
      boardId: 'b-1',
      columnId: 'c-2',
      title: 'De outra pessoa',
      idempotencyKey: 'outra-pessoa',
    });
    const panel = openCard('Contrato');

    fireEvent.change(within(panel).getByLabelText('Coluna'), {
      target: { value: 'c-2' },
    });
    await settle();

    expect(
      screen.getByText(
        'Em andamento está com 2 de 2 cartões. Seu cartão continua em A fazer.',
      ),
    ).toBeTruthy();
    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
  });

  it('cria o card pelo serviço e o mostra na coluna', async () => {
    const service = serviceWith(SALES);
    renderWorkspace(service);
    await settle();

    fireEvent.click(
      within(lane('A fazer')).getByRole('button', { name: 'Adicionar card' }),
    );
    const input = screen.getByRole('textbox', {
      name: 'Título do novo card em A fazer',
    });
    fireEvent.change(input, { target: { value: 'Orçamento' } });
    fireEvent.submit(input);
    await settle();

    expect(cardTitles('A fazer')).toEqual([
      'Contrato',
      'Proposta',
      'Orçamento',
    ]);
    expect(service.calls.map((call) => call.method)).toContain('createCard');
  });

  it('na edição com a revisão velha, mostra o card relido e avisa', async () => {
    const service = serviceWith(SALES);
    renderWorkspace(service);
    await settle();
    const panel = openCard('Contrato');
    service.editElsewhere('x', 'Contrato revisto');

    fireEvent.change(within(panel).getByLabelText('Título'), {
      target: { value: 'Contrato novo' },
    });
    await settle();

    expect(
      screen.getByText(BOARD_ERROR_MESSAGES.precondition_failed),
    ).toBeTruthy();
    expect(cardTitles('A fazer')).toEqual(['Contrato revisto', 'Proposta']);
  });

  it('avisa a falha passageira do comando e reenvia com "Tentar de novo"', async () => {
    const service = serviceWith(SALES);
    renderWorkspace(service);
    await settle();
    service.failNext('createCard', {
      kind: 'server',
      status: 502,
      code: 'board_unavailable',
    });

    fireEvent.click(
      within(lane('A fazer')).getByRole('button', { name: 'Adicionar card' }),
    );
    const input = screen.getByRole('textbox', {
      name: 'Título do novo card em A fazer',
    });
    fireEvent.change(input, { target: { value: 'Orçamento' } });
    fireEvent.submit(input);
    await settle();
    expect(
      screen.getByText(/As últimas mudanças ainda não foram gravadas/),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await settle();

    expect(cardTitles('A fazer')).toEqual([
      'Contrato',
      'Proposta',
      'Orçamento',
    ]);
    expect(
      screen.queryByText(/As últimas mudanças ainda não foram gravadas/),
    ).toBeNull();
  });

  it('ao voltar por um link que pede outro quadro, abre o quadro pedido', async () => {
    const service = serviceWith(SALES, { id: 'b-2', name: 'Compras' });
    window.history.replaceState(null, '', '/quadro');
    const { rerender } = render(workspaceTree({ service }));
    await settle();

    act(() => rerender(workspaceTree({ service, visible: false })));
    window.history.replaceState(null, '', '/quadro?quadro=b-2');
    act(() => rerender(workspaceTree({ service })));
    await settle();

    expect(
      screen.getByRole('option', { name: 'Compras', selected: true }),
    ).toBeTruthy();
  });

  it('volta o quadro à lista, com o aviso, quando o serviço não o exclui', async () => {
    const service = serviceWith(SALES, { id: 'b-2', name: 'Zeladoria' });
    renderWorkspace(service);
    await settle();
    service.failNext('removeBoard', {
      kind: 'server',
      status: 403,
      code: 'forbidden',
    });

    fireEvent.click(screen.getByRole('button', { name: 'Excluir quadro' }));
    const dialog = await screen.findByRole('dialog', {
      name: /^Excluir o quadro/,
    });
    const removed = dialog.querySelector('.modal-title')?.textContent ?? '';
    const name = removed.replace('Excluir o quadro ', '');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));
    await settle();

    expect(
      screen.getByText(
        `Não foi possível excluir o quadro ${name}. ${BOARD_ERROR_MESSAGES.forbidden}`,
      ),
    ).toBeTruthy();
    expect(screen.getByRole('option', { name })).toBeTruthy();
  });

  it('renomeia o quadro pela janela "Configurar quadro"', async () => {
    const service = serviceWith(SALES);
    renderWorkspace(service);
    await settle();

    fireEvent.click(screen.getByRole('button', { name: 'Configurar quadro' }));
    const dialog = await screen.findByRole('dialog', {
      name: 'Configurar quadro',
    });
    fireEvent.change(within(dialog).getByLabelText('Nome do quadro'), {
      target: { value: 'Vendas 2026' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    await settle();

    expect(
      screen.getByRole('option', { name: 'Vendas 2026', selected: true }),
    ).toBeTruthy();
    expect(service.calls.map((call) => call.method)).toContain('changeBoard');
  });

  it('abre o quadro sem receber as pessoas, com as do access do painel', async () => {
    render(workspaceTree({ service: serviceWith(SALES), withPeople: false }));
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
  });

  it('ao voltar por um link que pede um quadro que não existe, fica no quadro aberto', async () => {
    const service = serviceWith(SALES);
    window.history.replaceState(null, '', '/quadro');
    const { rerender } = render(workspaceTree({ service }));
    await settle();

    act(() => rerender(workspaceTree({ service, visible: false })));
    window.history.replaceState(null, '', '/quadro?quadro=sumiu');
    act(() => rerender(workspaceTree({ service })));
    await settle();

    expect(
      screen.getByRole('option', { name: 'Vendas', selected: true }),
    ).toBeTruthy();
    expect(new URL(window.location.href).searchParams.get('quadro')).toBe(
      'b-1',
    );
  });
});
