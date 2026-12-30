import { screen, within } from '@testing-library/react';

import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeChildActivation } from '@/shared/api/run-child-fake';
import type { RunActivation } from '@/shared/api/run-contract';

import type { BoardCard } from '../model/board';
import { ProcessSection } from './process-section';
import {
  ALL_PROCESS_PERMISSIONS,
  fakeProcessCommands,
  renderProcessScreen,
} from './process-section-test-kit';

const RESERVED: BoardCard = {
  id: 'card-1',
  title: 'Pedido de compra',
  run: { runId: 'run-1', startPending: false },
};

function renderChildSection(activations: readonly RunActivation[]) {
  renderProcessScreen({
    runs: fakeRunApi([fakeRun({ activations })]),
    permissions: ALL_PROCESS_PERMISSIONS,
    children: (
      <ProcessSection
        card={RESERVED}
        commands={fakeProcessCommands()}
        onOpenCard={vi.fn()}
      />
    ),
  });
}

function stepItem(stepName: string): HTMLElement {
  const item = screen.getByText(stepName).closest('li');
  if (item === null) {
    throw new Error(`A etapa "${stepName}" não está na lista de etapas.`);
  }
  return item;
}

describe('ProcessSection: etapa que espera a execução filha', () => {
  it('diz que aguarda a execução filha, com a causa e o link para abri-la', async () => {
    renderChildSection([fakeChildActivation()]);

    expect(await screen.findByText('Aguardando a execução filha')).toBeTruthy();
    expect(
      screen.getByText('A etapa "Cobrança" espera a execução filha terminar.'),
    ).toBeTruthy();
    const links = screen.getAllByRole('link', {
      name: 'Abrir a execução filha',
    });
    expect(links).toHaveLength(2);
    for (const link of links) {
      expect(link.getAttribute('href')).toBe(
        '/processos/execucao?run=run-2&espaco=w-1',
      );
    }
  });

  it('mostra na própria etapa o que ela espera e o link da filha', async () => {
    renderChildSection([fakeChildActivation()]);

    await screen.findByText('Aguardando a execução filha');
    const step = within(stepItem('Cobrança'));

    expect(step.getByText(/Espera a execução filha terminar\./)).toBeTruthy();
    expect(
      step
        .getByRole('link', { name: 'Abrir a execução filha' })
        .getAttribute('href'),
    ).toBe('/processos/execucao?run=run-2&espaco=w-1');
  });

  it('com duas filhas, diz de qual etapa é cada link', async () => {
    renderChildSection([
      fakeChildActivation(),
      fakeChildActivation({
        activationId: 'token-5',
        stepName: 'Cadastro',
        childRunId: 'run-3',
      }),
    ]);

    await screen.findByText('Aguardando a execução filha');

    const first = screen.getAllByRole('link', {
      name: 'Abrir a execução filha de "Cobrança"',
    });
    const second = screen.getAllByRole('link', {
      name: 'Abrir a execução filha de "Cadastro"',
    });
    expect(first[0]?.getAttribute('href')).toBe(
      '/processos/execucao?run=run-2&espaco=w-1',
    );
    expect(second[0]?.getAttribute('href')).toBe(
      '/processos/execucao?run=run-3&espaco=w-1',
    );
  });

  it('sem o endereço da filha, diz a espera e não oferece o link', async () => {
    renderChildSection([fakeChildActivation({ childRunId: undefined })]);

    expect(await screen.findByText('Aguardando a execução filha')).toBeTruthy();

    expect(
      screen.queryByRole('link', { name: /Abrir a execução filha/ }),
    ).toBeNull();
    expect(
      within(stepItem('Cobrança')).getByText(
        'Espera a execução filha terminar.',
      ),
    ).toBeTruthy();
  });
});
