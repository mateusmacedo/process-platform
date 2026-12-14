import { screen, within } from '@testing-library/react';

import { fakeActivityActivation } from '@/shared/api/run-activity-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import type { RunActivation } from '@/shared/api/run-contract';

import type { BoardCard } from '../model/board';
import { ProcessSection } from './process-section';
import {
  fakeProcessCommands,
  renderProcessScreen,
} from './process-section-test-kit';

const RESERVED: BoardCard = {
  id: 'card-1',
  title: 'Pedido de compra',
  run: { runId: 'run-1', startPending: false },
};

function renderActivitySection(activations: readonly RunActivation[]) {
  return renderProcessScreen({
    runs: fakeRunApi([fakeRun({ activations })]),
    children: (
      <ProcessSection
        card={RESERVED}
        commands={fakeProcessCommands()}
        onOpenCard={vi.fn()}
        onAnnounce={vi.fn()}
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

describe('ProcessSection: etapa que executa uma atividade', () => {
  it('diz que o processo executa uma atividade e que a etapa segue sozinha', async () => {
    renderActivitySection([fakeActivityActivation()]);

    expect(await screen.findByText('Executando uma atividade')).toBeTruthy();
    expect(
      screen.getByText(
        'A etapa "Avisar o fornecedor" executa uma atividade automática.',
      ),
    ).toBeTruthy();
    expect(
      screen.getByText(/a etapa segue sozinha quando a atividade terminar/),
    ).toBeTruthy();
  });

  it('mostra a etapa como "Executando" com o título da atividade, e sem botão', async () => {
    renderActivitySection([fakeActivityActivation()]);

    await screen.findByText('Executando uma atividade');
    const step = within(stepItem('Avisar o fornecedor'));

    expect(step.getByText('Executando: Requisição HTTP')).toBeTruthy();
    expect(step.queryByRole('button')).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
  });

  it('chama de "Atividade automática" a etapa que não traz o título', async () => {
    renderActivitySection([
      fakeActivityActivation({ activityTitle: undefined }),
    ]);

    await screen.findByText('Executando uma atividade');

    expect(
      within(stepItem('Avisar o fornecedor')).getByText(
        'Executando: Atividade automática',
      ),
    ).toBeTruthy();
  });
});
