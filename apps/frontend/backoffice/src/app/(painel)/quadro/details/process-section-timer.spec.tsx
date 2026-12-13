import { screen, within } from '@testing-library/react';

import {
  FAKE_TIMER_DUE_AT,
  fakeRun,
  fakeRunApi,
  fakeTimerActivation,
} from '@/shared/api/run-api-fake';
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

function renderWaitingSection(activations: readonly RunActivation[]) {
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

describe('ProcessSection: etapa que espera o temporizador', () => {
  it('diz que a etapa espera o temporizador e quando ele vence', async () => {
    renderWaitingSection([fakeTimerActivation()]);

    expect(await screen.findByText('Aguardando o temporizador')).toBeTruthy();
    expect(
      screen.getByText('A etapa "Esperar a resposta" espera o temporizador.'),
    ).toBeTruthy();
    expect(screen.getByText('Vence em:')).toBeTruthy();
    expect(
      document.querySelector(`dd time[datetime="${FAKE_TIMER_DUE_AT}"]`),
    ).not.toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
  });

  it('mostra a etapa como Temporizador, com o vencimento, e sem ações de pessoa', async () => {
    renderWaitingSection([fakeTimerActivation()]);

    await screen.findByText('Aguardando o temporizador');
    const step = within(stepItem('Esperar a resposta'));

    expect(step.getByText(/Temporizador · Vence em/)).toBeTruthy();
    expect(
      document.querySelector(`li time[datetime="${FAKE_TIMER_DUE_AT}"]`),
    ).not.toBeNull();
    expect(step.queryByRole('button')).toBeNull();
  });

  it('mostra só Temporizador quando o serviço não informa o vencimento', async () => {
    renderWaitingSection([fakeTimerActivation({ dueAt: undefined })]);

    await screen.findByText('Aguardando o temporizador');

    expect(
      within(stepItem('Esperar a resposta')).getByText('Temporizador'),
    ).toBeTruthy();
    expect(screen.queryByText('Vence em:')).toBeNull();
  });
});
