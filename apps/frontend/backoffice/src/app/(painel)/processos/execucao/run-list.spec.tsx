import { render, screen, within } from '@testing-library/react';

import type { CardData } from '@/shared/api/board-contract';
import { PANEL_API_OFF_MESSAGE } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  deliveryPlan,
  deliveryRun,
  storedPlan,
  testServiceBoard,
} from '@/shared/process/board-runs-test-kit';
import {
  type FakeServiceBoard,
  serviceCard,
} from '@/shared/process/board-service-records';
import {
  begin,
  end,
  planOf,
  resolve,
  STARTED_AT,
  step,
} from '@/shared/process/engine-test-kit';
import { parallelPlan } from '@/shared/process/engine-test-plans';
import type { ProcessRun } from '@/shared/process/run';

import { serviceServer } from '../service-test-kit';
import { RunList } from './run-list';
import {
  cardsInOrder,
  renderList,
  sales,
  startRemoteList,
  stopRemoteList,
  support,
} from './run-list-remote-test-kit';

/** Execução atrasada: está em "Separar" há mais de 1 hora. */
function lateRun(overrides: Partial<ProcessRun> = {}): ProcessRun {
  const run = deliveryRun(overrides);
  const tokens = run.tokens.map((token) => ({
    ...token,
    since: '2026-11-26T08:00:00.000Z',
  }));
  return { ...run, tokens };
}

interface OrderParams {
  readonly number: number;
  /** A execução do card; sem ela, o card fica sem processo. */
  readonly process?: unknown;
}

/** O card `QD-<número> Atender o pedido`. */
function order(params: OrderParams): CardData {
  const { number, process } = params;
  return serviceCard({
    id: `card-${number}`,
    number,
    title: 'Atender o pedido',
    process,
  });
}

interface SalesParams {
  readonly cards: readonly CardData[];
  /** Roteiros guardados no quadro; sem valor, o de entrega. */
  readonly processes?: readonly unknown[];
}

/** O quadro "Vendas" (`board-1`) com os cards dados. */
function salesWith(params: SalesParams): FakeServiceBoard {
  const { cards, processes } = params;
  return testServiceBoard({ id: 'board-1', name: 'Vendas', cards, processes });
}

function renderBoards(boards: readonly FakeServiceBoard[]): void {
  renderList({ api: serviceServer({ boards }).api });
}

function table() {
  return screen.findByRole('table', { name: 'Execuções em andamento' });
}

/** As linhas das execuções, sem a do cabeçalho. */
async function runRows(): Promise<HTMLElement[]> {
  const rows = within(await table()).getAllByRole('row');
  return rows.slice(1);
}

describe('RunList', () => {
  beforeEach(startRemoteList);
  afterEach(stopRemoteList);

  it('dá à tabela um cabeçalho por coluna', async () => {
    renderBoards([sales]);

    const headers = within(await table()).getAllByRole('columnheader');
    expect(headers.map((header) => header.textContent)).toEqual([
      'Processo',
      'Card',
      'Quadro',
      'Etapa atual',
      'Progresso',
      'Início',
      'Diagrama',
    ]);
  });

  it('mostra em cada linha o processo com a versão, o card, o quadro, a etapa, o progresso e o início', async () => {
    renderBoards([sales]);
    const [row] = await runRows();

    expect(within(row).getByRole('rowheader').textContent).toBe(
      'Atendimento Versão 1',
    );
    const cells = within(row).getAllByRole('cell');
    expect(cells.slice(0, 4).map((cell) => cell.textContent)).toEqual([
      'QD-1 Atender o pedido',
      'Vendas',
      'Separar',
      '0 de 2 etapas',
    ]);
    const started = cells[4]?.querySelector('time');
    expect(started?.getAttribute('dateTime')).toBe(STARTED_AT);
    expect(started?.textContent).toMatch(/^\d{2}\/\d{2}\/\d{4},? \d{2}:\d{2}$/);
  });

  it('conta as etapas feitas no progresso', async () => {
    const process = resolve({
      plan: deliveryPlan,
      run: deliveryRun(),
      stepRef: 'pick',
    });
    renderBoards([salesWith({ cards: [order({ number: 1, process })] })]);
    const [row] = await runRows();

    expect(within(row).getByText('1 de 2 etapas')).toBeTruthy();
    expect(within(row).getByText('Entregar')).toBeTruthy();
  });

  it('escreve o progresso no singular quando o processo tem uma etapa só', async () => {
    const plan = planOf([
      step({ id: 'start', kind: 'start', to: 'only' }),
      step({ id: 'only', to: 'end' }),
      end({ id: 'end' }),
    ]);
    const board = salesWith({
      cards: [order({ number: 1, process: begin(plan) })],
      processes: [storedPlan(plan)],
    });
    renderBoards([board]);
    const [row] = await runRows();

    expect(within(row).getByText('0 de 1 etapa')).toBeTruthy();
  });

  it('escreve o atraso na etapa que passou do prazo, e não nas que estão em dia', async () => {
    const cards = [
      order({ number: 1, process: deliveryRun() }),
      order({ number: 2, process: lateRun() }),
    ];
    renderBoards([salesWith({ cards })]);
    const [lateRow, inTimeRow] = await runRows();

    expect(within(lateRow).getAllByRole('cell')[2]?.textContent).toBe(
      'Separar Atrasada',
    );
    expect(within(inTimeRow).queryByText('Atrasada')).toBeNull();
  });

  it('mostra como espera a etapa parada numa junção, ao lado da que ainda falta', async () => {
    const process = resolve({
      plan: parallelPlan,
      run: begin(parallelPlan),
      stepRef: 'a',
    });
    const board = salesWith({
      cards: [order({ number: 1, process })],
      processes: [storedPlan(parallelPlan)],
    });
    renderBoards([board]);
    const [row] = await runRows();

    const steps = within(row).getAllByRole('listitem');
    expect(steps.map((item) => item.textContent).sort()).toEqual([
      'b',
      'join Em espera',
    ]);
  });

  it('diz que não há etapa ativa na execução cujas fichas saíram do roteiro', async () => {
    const run = deliveryRun();
    const lost = run.tokens.map((token) => ({ ...token, stepRef: 'sumiu' }));
    const process = { ...run, tokens: lost };
    renderBoards([salesWith({ cards: [order({ number: 1, process })] })]);
    const [row] = await runRows();

    expect(within(row).getByText('Sem etapa ativa')).toBeTruthy();
  });

  it('põe as atrasadas primeiro e, depois, as iniciadas há mais tempo', async () => {
    const cards = [
      order({
        number: 1,
        process: deliveryRun({ startedAt: '2026-11-25T09:00:00.000Z' }),
      }),
      order({
        number: 2,
        process: deliveryRun({ startedAt: '2026-11-20T09:00:00.000Z' }),
      }),
      order({
        number: 3,
        process: lateRun({ startedAt: '2026-11-26T08:00:00.000Z' }),
      }),
    ];
    renderBoards([salesWith({ cards })]);

    expect(await cardsInOrder()).toEqual([
      'QD-3 Atender o pedido',
      'QD-2 Atender o pedido',
      'QD-1 Atender o pedido',
    ]);
  });

  it('junta as execuções de todos os quadros, cada uma com o nome do quadro dela', async () => {
    renderBoards([sales, support]);
    const rows = await runRows();

    expect(
      rows.map((row) => within(row).getAllByRole('cell')[1]?.textContent),
    ).toEqual(['Vendas', 'Suporte']);
  });

  it('sem execução em andamento, orienta a iniciar um processo num card e leva ao quadro', async () => {
    renderBoards([salesWith({ cards: [order({ number: 1 })] })]);

    expect(
      await screen.findByText('Nenhuma execução em andamento.'),
    ).toBeTruthy();
    expect(
      screen.getByText(
        'Para começar uma, abra um card do quadro e inicie um processo nele.',
      ),
    ).toBeTruthy();
    const board = screen.getByRole('link', { name: 'Ir para o quadro' });
    expect(board.getAttribute('href')).toBe('/quadro');
    expect(screen.queryByRole('table')).toBeNull();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('cita todos os quadros que não pôde ler, mesmo sem execução nenhuma para mostrar', async () => {
    const idle = testServiceBoard({
      id: 'board-3',
      name: 'Compras',
      cards: [order({ number: 5 })],
    });
    const { service, api } = serviceServer({ boards: [sales, support, idle] });
    service.failNext({ operation: 'viewBoard', kind: 'server' });
    service.failNext({ operation: 'viewBoard', kind: 'server' });

    renderList({ api });

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível ler os quadros Vendas, Suporte. A lista pode estar incompleta.',
    );
    expect(screen.getByText('Nenhuma execução em andamento.')).toBeTruthy();
  });
});

describe('RunList sem a API do painel', () => {
  it('diz que os quadros precisam da API, sem oferecer a nova tentativa', async () => {
    render(
      <PanelApiProvider value={null}>
        <RunList />
      </PanelApiProvider>,
    );

    expect(await screen.findByText(PANEL_API_OFF_MESSAGE)).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
    expect(screen.queryByRole('table')).toBeNull();
    expect(screen.queryByText('Nenhuma execução em andamento.')).toBeNull();
  });
});
