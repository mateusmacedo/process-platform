import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeChildRun } from '@/shared/api/run-child-fake';

import { testBoard, testCard } from '../board-reads-test-kit';
import { RunList } from './run-list';
import { renderRunScreen } from './run-screen-test-kit';

const ACTIVE = fakeRun();
const PAUSED = fakeRun({ runId: 'run-2', lifecycle: 'paused' });
const FAILED = fakeRun({
  runId: 'run-3',
  lifecycle: 'closed',
  activations: [],
  closing: {
    cause: 'failed',
    outcome: null,
    reason: 'Versão desativada',
    closedAt: '2026-12-10T10:00:00.000Z',
  },
});

describe('RunList', () => {
  it('lista as execuções em andamento do workspace, com o cartão, o quadro e o diagrama', async () => {
    const runs = fakeRunApi([ACTIVE, PAUSED]);
    renderRunScreen({
      runs,
      boards: [testBoard()],
      cards: [testCard()],
      children: <RunList />,
    });

    const table = await screen.findByRole('table');
    const rows = within(table).getAllByRole('row');
    expect(rows).toHaveLength(2);
    expect(
      within(rows[1] as HTMLElement).getByText('Em andamento'),
    ).toBeTruthy();
    const card = await within(table).findByRole('link', {
      name: 'CP-1 Pedido de compra',
    });
    expect(card.getAttribute('href')).toBe(
      '/quadro?quadro=board-1&card=CP-1&espaco=w-1',
    );
    expect(await within(table).findByText('Compras')).toBeTruthy();
    const diagram = within(table).getByRole('link', {
      name: 'Ver o diagrama da execução de Compras, versão 1',
    });
    expect(diagram.getAttribute('href')).toBe(
      '/processos/execucao?run=run-1&espaco=w-1',
    );
    expect(runs.listings).toMatchObject([
      { workspaceId: 'w-1', state: 'active' },
    ]);
  });

  it('filtra pela situação no serviço, inclusive todas', async () => {
    const runs = fakeRunApi([ACTIVE, PAUSED, FAILED]);
    renderRunScreen({ runs, children: <RunList /> });

    const filter = await screen.findByLabelText('Situação');
    fireEvent.change(filter, { target: { value: 'closed' } });
    expect(await screen.findByText('Falhou')).toBeTruthy();

    fireEvent.change(filter, { target: { value: '' } });
    await waitFor(() => expect(screen.getAllByRole('row')).toHaveLength(4));
    expect(runs.listings.at(-1)).toMatchObject({ state: undefined });
  });

  it('sem execuções, diz como começar uma', async () => {
    renderRunScreen({ children: <RunList /> });

    expect(
      await screen.findByText('Nenhuma execução com esta situação.'),
    ).toBeTruthy();
    const board = screen.getByRole('link', { name: 'Ir para o quadro' });
    expect(board.getAttribute('href')).toBe('/quadro?espaco=w-1');
  });

  it('com a leitura falhando, oferece a nova tentativa', async () => {
    const runs = fakeRunApi([ACTIVE]);
    runs.failNext('listRuns', failed({ kind: 'server', status: 502 }));
    renderRunScreen({ runs, children: <RunList /> });

    expect(
      await screen.findByText('Não foi possível carregar as execuções.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /Tentar de novo/ }));

    expect(await screen.findByRole('table')).toBeTruthy();
  });

  it('carrega a página seguinte quando a pessoa pede', async () => {
    const runs = fakeRunApi([ACTIVE, fakeRun({ runId: 'run-9' })]);
    runs.setPageSize(1);
    renderRunScreen({ runs, children: <RunList /> });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais execuções' }),
    );

    await waitFor(() => expect(screen.getAllByRole('row')).toHaveLength(3));
    expect(
      screen.queryByRole('button', { name: 'Carregar mais execuções' }),
    ).toBeNull();
  });

  it('marca a execução filha com o link da execução mãe, e só ela', async () => {
    const runs = fakeRunApi([ACTIVE, fakeChildRun()]);
    renderRunScreen({ runs, children: <RunList /> });

    const table = await screen.findByRole('table');
    const rows = within(table).getAllByRole('row');
    const mother = within(rows[1] as HTMLElement);
    const child = within(rows[2] as HTMLElement);

    expect(mother.queryByText(/Filha da/)).toBeNull();
    expect(child.getByText(/Filha da/)).toBeTruthy();
    const parent = child.getByRole('link', {
      name: 'Ver a execução mãe de Cobrança, versão 1',
    });
    expect(parent.getAttribute('href')).toBe(
      '/processos/execucao?run=run-1&espaco=w-1',
    );
  });
});
