import {
  fireEvent,
  type RenderResult,
  render,
  screen,
  within,
} from '@testing-library/react';

import { PANEL_API_OFF_MESSAGE, type PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  storedPlan,
  testServiceBoard,
} from '@/shared/process/board-runs-test-kit';
import { serviceCard } from '@/shared/process/board-service-records';
import {
  begin,
  end,
  planOf,
  resolve,
  step,
} from '@/shared/process/engine-test-kit';

import {
  ServiceProviders,
  serviceServer,
  stubWorkspaceMembers,
} from '../service-test-kit';
import { TaskInbox } from './task-inbox';
import { TASK_FILTER_STORAGE_KEY } from './use-task-filter';

/** Duas horas depois do início das execuções de teste: "Separar", com prazo de 1 hora, está atrasada. */
const NOW = '2026-11-26T12:00:00.000Z';

/** Roteiro de teste: Início > Separar (papel Estoque, prazo de 1 hora) > Cobrar (papel Financeiro) > Fim. */
const plan = planOf([
  step({ id: 'start', kind: 'start', to: 'pick' }),
  step({
    id: 'pick',
    to: 'bill',
    data: {
      label: 'Separar',
      role: 'Estoque',
      dueIn: { amount: 1, unit: 'hours' },
    },
  }),
  step({
    id: 'bill',
    to: 'end',
    data: { label: 'Cobrar', role: 'Financeiro' },
  }),
  end({ id: 'end' }),
]);

/** Quadro "Vendas": o pedido da Ana está em "Separar", atrasado; a cobrança, sem responsável, está em "Cobrar". */
const sales = testServiceBoard({
  id: 'board-1',
  name: 'Vendas',
  processes: [storedPlan(plan)],
  cards: [
    serviceCard({
      id: 'card-1',
      number: 1,
      title: 'Atender o pedido',
      assigneeId: 'p1',
      process: begin(plan),
    }),
    serviceCard({
      id: 'card-2',
      number: 2,
      title: 'Cobrar o cliente',
      process: resolve({ plan, run: begin(plan), stepRef: 'pick' }),
    }),
  ],
});

/** A caixa de tarefas com a sessão e a API do painel; sem `api`, a do serviço com o quadro "Vendas". */
function renderInbox(
  api: PanelApi = serviceServer({ boards: [sales] }).api,
): RenderResult {
  return render(
    <ServiceProviders api={api}>
      <TaskInbox />
    </ServiceProviders>,
  );
}

function table() {
  return screen.findByRole('table', { name: 'Tarefas esperando ação' });
}

/** A etapa de cada linha, na ordem da tabela. */
async function stepsInOrder(): Promise<(string | null)[]> {
  const rows = within(await table())
    .getAllByRole('row')
    .slice(1);
  return rows.map(
    (row) => within(row).getByRole('rowheader').textContent ?? null,
  );
}

describe('TaskInbox', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(NOW));
    stubWorkspaceMembers([{ personId: 'p1', name: 'Ana Souza' }]);
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    window.localStorage.clear();
  });

  it('mostra o carregamento enquanto lê e, depois, as tarefas com as atrasadas primeiro', async () => {
    renderInbox();

    expect(screen.getByText('Carregando as tarefas…')).toBeTruthy();
    expect(await stepsInOrder()).toEqual(['Separar Atrasada', 'Cobrar']);
    expect(screen.getByText('2 tarefas')).toBeTruthy();
  });

  it('mostra em cada linha o processo, o card com o link, o quadro, o papel, o responsável e o prazo', async () => {
    renderInbox();

    const [late, open] = within(await table())
      .getAllByRole('row')
      .slice(1);
    const lateCells = within(late as HTMLElement)
      .getAllByRole('cell')
      .map((cell) => cell.textContent);
    const openCells = within(open as HTMLElement)
      .getAllByRole('cell')
      .map((cell) => cell.textContent);

    expect(lateCells.slice(0, 5)).toEqual([
      'Processo Versão 1',
      'QD-1 Atender o pedido',
      'Vendas',
      'Estoque',
      'Ana Souza',
    ]);
    expect(openCells.slice(3, 5)).toEqual(['Financeiro', 'Sem responsável']);
    expect(openCells.at(-1)).toBe('Sem prazo');
    expect(
      screen
        .getByRole('link', { name: 'QD-1 Atender o pedido' })
        .getAttribute('href'),
    ).toBe('/quadro?quadro=board-1&card=QD-1');
  });

  it('filtra por papel, por card sem responsável e pelas atrasadas, e limpa os filtros', async () => {
    renderInbox();
    await table();

    fireEvent.change(screen.getByLabelText('Papel'), {
      target: { value: 'Financeiro' },
    });
    expect(await stepsInOrder()).toEqual(['Cobrar']);
    expect(screen.getByText('1 de 2 tarefas')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Limpar filtros' }));
    fireEvent.change(screen.getByLabelText('Responsável'), {
      target: { value: 'Ana Souza' },
    });
    expect(await stepsInOrder()).toEqual(['Separar Atrasada']);

    fireEvent.change(screen.getByLabelText('Responsável'), {
      target: { value: '' },
    });
    fireEvent.click(screen.getByRole('checkbox', { name: 'Só atrasadas' }));
    expect(await stepsInOrder()).toEqual(['Separar Atrasada']);
  });

  it('diz quando nenhuma tarefa passa nos filtros', async () => {
    renderInbox();
    await table();

    fireEvent.change(screen.getByLabelText('Papel'), {
      target: { value: 'Financeiro' },
    });
    fireEvent.click(screen.getByRole('checkbox', { name: 'Só atrasadas' }));

    expect(
      screen.getByText('Nenhuma tarefa passa nos filtros escolhidos.'),
    ).toBeTruthy();
    expect(screen.getByText('0 de 2 tarefas')).toBeTruthy();
  });

  it('lembra o filtro neste navegador e ignora o papel lembrado que não existe mais', async () => {
    const api = serviceServer({ boards: [sales] }).api;
    const first = renderInbox(api);
    await table();
    fireEvent.change(screen.getByLabelText('Papel'), {
      target: { value: 'Estoque' },
    });
    first.unmount();

    renderInbox(api);
    expect(await stepsInOrder()).toEqual(['Separar Atrasada']);

    window.localStorage.setItem(
      TASK_FILTER_STORAGE_KEY,
      JSON.stringify({ role: 'Compras', assignee: 7 }),
    );
    first.unmount();
    renderInbox(api);
    expect((await screen.findAllByText('2 tarefas')).length).toBeGreaterThan(0);
  });

  it('sem tarefa esperando, diz de onde elas vêm e leva ao quadro', async () => {
    const empty = testServiceBoard({
      id: 'board-1',
      name: 'Vendas',
      cards: [],
    });

    renderInbox(serviceServer({ boards: [empty] }).api);

    expect(await screen.findByText('Nenhuma tarefa esperando.')).toBeTruthy();
    expect(
      screen
        .getByRole('link', { name: 'Ir para o quadro' })
        .getAttribute('href'),
    ).toBe('/quadro');
  });

  it('lê o responsável de cada card pelos membros do espaço de trabalho', async () => {
    renderInbox();

    expect(await stepsInOrder()).toEqual(['Separar Atrasada', 'Cobrar']);
    const [late] = within(await table())
      .getAllByRole('row')
      .slice(1);
    expect(within(late as HTMLElement).getByText('Ana Souza')).toBeTruthy();
  });

  it('quando a lista de quadros falha, oferece tentar de novo e mostra as tarefas depois', async () => {
    const { service, api } = serviceServer({ boards: [sales] });
    service.failNext({ operation: 'listBoards', kind: 'network' });
    renderInbox(api);

    expect(
      await screen.findByText('Não foi possível carregar as tarefas.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /Tentar/ }));

    expect(await stepsInOrder()).toEqual(['Separar Atrasada', 'Cobrar']);
  });
});

describe('TaskInbox sem a API do painel', () => {
  it('diz que os quadros precisam da API, sem oferecer a nova tentativa', async () => {
    render(
      <PanelApiProvider value={null}>
        <TaskInbox />
      </PanelApiProvider>,
    );

    expect(await screen.findByText(PANEL_API_OFF_MESSAGE)).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Tentar/ })).toBeNull();
    expect(screen.queryByText('Nenhuma tarefa esperando.')).toBeNull();
  });
});
