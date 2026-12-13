import { render, screen } from '@testing-library/react';

import {
  FAKE_SIGNAL_EVENT,
  fakeRun,
  fakeSignalActivation,
} from '@/shared/api/run-api-fake';

import { SignalWaitFacts, signalWaitOf, signalWaitText } from './signal-wait';

const DUE_AT = '2026-12-12T09:00:00.000Z';

describe('signalWaitOf', () => {
  it('lê a ativação, o evento e o prazo da etapa que espera um sinal', () => {
    const activation = fakeSignalActivation({ dueAt: DUE_AT });

    expect(signalWaitOf(activation)).toEqual({
      activationId: 'token-3',
      eventName: FAKE_SIGNAL_EVENT,
      dueAt: DUE_AT,
    });
  });

  it('não vê espera por sinal na etapa que espera outra coisa', () => {
    const person = fakeRun().activations[0];

    expect(person && signalWaitOf(person)).toBeNull();
  });

  it('não oferece o sinal quando o serviço não informou a ativação', () => {
    expect(signalWaitOf(fakeSignalActivation({ activationId: '' }))).toBeNull();
  });
});

describe('signalWaitText', () => {
  it('diz o evento esperado', () => {
    expect(signalWaitText({ activationId: 'a', eventName: 'pago' })).toBe(
      'Espera o evento "pago".',
    );
  });

  it('diz só que espera um sinal quando o nó não define o evento', () => {
    expect(signalWaitText({ activationId: 'a' })).toBe('Espera um sinal.');
  });
});

describe('SignalWaitFacts', () => {
  it('mostra o evento esperado e o prazo, legível e também para as máquinas', () => {
    render(
      <SignalWaitFacts
        wait={{ activationId: 'a', eventName: 'pago', dueAt: DUE_AT }}
      />,
    );

    expect(screen.getByText(/Espera o evento "pago"\. Prazo:/)).toBeTruthy();
    expect(document.querySelector(`time[datetime="${DUE_AT}"]`)).not.toBeNull();
  });

  it('sem prazo no nó, não fala de prazo', () => {
    render(<SignalWaitFacts wait={{ activationId: 'a', eventName: 'pago' }} />);

    expect(screen.getByText('Espera o evento "pago".')).toBeTruthy();
    expect(screen.queryByText(/Prazo/)).toBeNull();
  });
});
