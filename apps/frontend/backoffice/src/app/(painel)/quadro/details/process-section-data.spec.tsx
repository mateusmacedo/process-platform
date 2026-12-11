import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import type {
  RunProcessData,
  RunStepData,
} from '@/shared/api/run-data-contract';

import type { BoardCard } from '../model/board';
import { ProcessSection } from './process-section';
import {
  fakeProcessCommands,
  type ProcessCommandsFake,
  renderProcessScreen,
} from './process-section-test-kit';

const RESERVED: BoardCard = {
  id: 'card-1',
  title: 'Pedido de compra',
  run: { runId: 'run-1', startPending: false },
};

const DOCUMENT = {
  version: 2,
  graph: {
    nodes: [
      {
        id: 'order',
        type: 'human-task',
        data: {
          label: 'Pedido',
          fields: [
            { id: 'f-valor', label: 'Valor', type: 'number', required: true },
          ],
        },
      },
      { id: 'range', type: 'decision', data: { label: 'Valor alto?' } },
    ],
  },
};

const DATA: RunProcessData = new Map<string, RunStepData>([
  ['order', { values: { valor: 500 }, exit: null, note: null, inputs: {} }],
  ['range', { values: {}, exit: 'Baixo', note: null, inputs: {} }],
]);

interface SectionParams {
  readonly card?: BoardCard;
  readonly commands?: ProcessCommandsFake;
}

function section({
  card = RESERVED,
  commands = fakeProcessCommands(),
}: SectionParams = {}) {
  return (
    <ProcessSection
      card={card}
      commands={commands}
      onOpenCard={vi.fn()}
      onAnnounce={vi.fn()}
    />
  );
}

async function openDataList(count: string): Promise<HTMLElement> {
  fireEvent.click(
    await screen.findByRole('button', { name: `Dados do processo (${count})` }),
  );
  return screen.getByRole('list', { name: 'Dados do processo' });
}

describe('ProcessSection: dados do processo e releitura do cartão', () => {
  it('lista os dados com o nome de cada etapa e o rótulo de cada campo do desenho da versão', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun({ data: DATA })]),
      processes: fakeProcessApi([
        { id: 'p-1', name: 'Compras', versions: [{ document: DOCUMENT }] },
      ]),
      children: section(),
    });

    const list = await openDataList('2 etapas');

    const order = within(list).getByText('Pedido').closest('li');
    if (order === null) {
      throw new Error('A etapa Pedido não está numa linha da lista.');
    }
    expect(within(order).getByText('Valor')).toBeTruthy();
    expect(within(order).getByText('500')).toBeTruthy();
    expect(within(list).getByText('Valor alto?')).toBeTruthy();
    expect(within(list).getByText('Caminho seguido')).toBeTruthy();
    expect(within(list).getByText('Baixo')).toBeTruthy();
  });

  it('sem o desenho da versão, lista pelo endereço da etapa e pela chave do dado', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun({ data: DATA })]),
      children: section(),
    });

    const list = await openDataList('2 etapas');

    expect(within(list).getByText('order')).toBeTruthy();
    expect(within(list).getByText('valor')).toBeTruthy();
  });

  it('sem dado, não mostra a lista', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun({ data: new Map() })]),
      children: section(),
    });

    expect(await screen.findByText('Aguardando sua decisão')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: /Dados do processo/ }),
    ).toBeNull();
  });

  it('pede ao quadro a releitura do cartão quando a execução do início pendente já começou, uma vez por leitura', async () => {
    const commands = fakeProcessCommands();
    const pending: BoardCard = {
      ...RESERVED,
      run: { runId: 'run-1', startPending: true },
    };
    const view = renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      children: section({ card: pending, commands }),
    });

    await waitFor(() =>
      expect(commands.rereadCard).toHaveBeenCalledWith('card-1'),
    );
    view.rerender(section({ card: { ...pending }, commands }));

    expect(commands.rereadCard).toHaveBeenCalledTimes(1);
  });

  it('pede a releitura quando a execução reservada encerrou', async () => {
    const commands = fakeProcessCommands();
    renderProcessScreen({
      runs: fakeRunApi([fakeRun({ lifecycle: 'closed', activations: [] })]),
      children: section({ commands }),
    });

    await waitFor(() =>
      expect(commands.rereadCard).toHaveBeenCalledWith('card-1'),
    );
  });

  it('não pede a releitura com o cartão em dia', async () => {
    const commands = fakeProcessCommands();
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      children: section({ commands }),
    });

    expect(await screen.findByText('Aguardando sua decisão')).toBeTruthy();
    expect(commands.rereadCard).not.toHaveBeenCalled();
  });
});
