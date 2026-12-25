import { render, screen } from '@testing-library/react';

import {
  FAKE_MESSAGE,
  fakeMessageActivation,
  fakeMessageSubscription,
  fakeRun,
} from '@/shared/api/run-api-fake';

import {
  type MessageWait,
  MessageWaitFacts,
  messageWaitKey,
  messageWaitsOf,
  messageWaitText,
} from './message-wait';

const DUE_AT = '2026-12-12T09:00:00.000Z';
const OWN: MessageWait = fakeMessageSubscription();
const onBoundary = (
  interrupting: boolean,
  name = 'Cancelado',
): MessageWait => ({
  ...OWN,
  exception: { id: 'x-1', name, interrupting },
});

describe('messageWaitsOf', () => {
  it('leva o prazo da ativação só à espera da própria etapa', () => {
    const run = fakeRun({
      activations: [fakeMessageActivation({ dueAt: DUE_AT })],
      messageSubscriptions: [OWN, onBoundary(true)],
    });

    expect(messageWaitsOf(run)).toEqual([
      { ...OWN, dueAt: DUE_AT },
      { ...onBoundary(true), dueAt: undefined },
    ]);
  });

  it('não acha espera na execução que não espera mensagem', () => {
    expect(messageWaitsOf(fakeRun())).toEqual([]);
  });
});

describe('messageWaitKey', () => {
  it('distingue a etapa da borda e uma mensagem da outra', () => {
    const keys = [
      OWN,
      onBoundary(true),
      { ...OWN, messageName: 'outra' },
      { ...OWN, activationId: 'token-9' },
    ].map(messageWaitKey);

    expect(new Set(keys).size).toBe(4);
  });
});

describe('texto da espera', () => {
  it.each<[MessageWait, string]>([
    [OWN, `Aguarda a mensagem "${FAKE_MESSAGE}".`],
    [
      onBoundary(true),
      `Aguarda a mensagem "${FAKE_MESSAGE}" pela borda "Cancelado", que interrompe a atividade.`,
    ],
    [
      onBoundary(false, ''),
      `Aguarda a mensagem "${FAKE_MESSAGE}" pela borda "sem nome", sem interromper a atividade.`,
    ],
  ])('diz %o', (wait, text) => {
    expect(messageWaitText(wait)).toBe(text);
  });

  it('mostra o prazo quando a espera tem um', () => {
    const { rerender } = render(
      <MessageWaitFacts wait={{ ...OWN, dueAt: DUE_AT }} />,
    );

    expect(screen.getByText(/Prazo:/).querySelector('time')?.dateTime).toBe(
      DUE_AT,
    );
    rerender(<MessageWaitFacts wait={OWN} />);
    expect(screen.queryByText(/Prazo:/)).toBeNull();
  });
});
