import { render, screen, within } from '@testing-library/react';

import type {
  RunSignalSubscription,
  RunStepException,
} from '@/shared/api/run-signals-contract';

import { RunStepSignals } from './run-step-signals';

const OWN: RunSignalSubscription = {
  activationId: 'token-1',
  step: 'n-pay',
  stepName: 'Pagar fornecedor',
  signalName: 'parada.geral',
  exception: null,
};

function onBoundary(
  exception: Partial<RunStepException>,
): RunSignalSubscription {
  return {
    ...OWN,
    exception: {
      id: 'x-stop',
      name: 'Parada geral',
      interrupting: true,
      ...exception,
    },
  };
}

describe('RunStepSignals: sinais escutados', () => {
  it('não mostra nada na etapa que não espera nem escuta sinal', () => {
    const { container } = render(
      <RunStepSignals waits={[]} subscriptions={[]} />,
    );

    expect(container.firstChild).toBeNull();
  });

  it.each<[string, RunSignalSubscription, string]>([
    ['o sinal da própria etapa', OWN, 'Aguarda o sinal "parada.geral".'],
    ['qualquer sinal', { ...OWN, signalName: null }, 'Aguarda qualquer sinal.'],
    [
      'a borda que interrompe',
      onBoundary({}),
      'Aguarda o sinal "parada.geral" pela borda "Parada geral", que interrompe a atividade.',
    ],
    [
      'a borda que não interrompe',
      onBoundary({ interrupting: false }),
      'Aguarda o sinal "parada.geral" pela borda "Parada geral", sem interromper a atividade.',
    ],
    [
      'a borda sem nome',
      { ...onBoundary({ name: '' }), signalName: null },
      'Aguarda qualquer sinal pela borda "sem nome", que interrompe a atividade.',
    ],
  ])('diz %s', (_, subscription, text) => {
    render(<RunStepSignals waits={[]} subscriptions={[subscription]} />);

    const section = screen.getByRole('region', { name: 'Sinal' });

    expect(within(section).getByRole('listitem').textContent).toBe(text);
    expect(within(section).queryByRole('button')).toBeNull();
  });

  it('põe a espera, com o registro, antes de cada sinal que a etapa escuta', () => {
    render(
      <RunStepSignals
        waits={[{ activationId: 'token-1' }]}
        subscriptions={[
          OWN,
          { ...OWN, signalName: 'lote.fechado' },
          onBoundary({}),
        ]}
        onRegister={vi.fn()}
      />,
    );

    const lines = screen
      .getAllByRole('listitem')
      .map((line) => line.textContent);

    expect(lines).toEqual([
      'Espera um sinal.Registrar sinal',
      'Aguarda o sinal "parada.geral".',
      'Aguarda o sinal "lote.fechado".',
      'Aguarda o sinal "parada.geral" pela borda "Parada geral", que interrompe a atividade.',
    ]);
  });
});
