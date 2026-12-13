import { fireEvent, screen, waitFor } from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';
import type { CardData } from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';

import type { BoardCard, BoardLane, CardCapacityWait } from '../model/board';
import { ProcessSection } from './process-section';
import {
  ALL_PROCESS_PERMISSIONS,
  fakeProcessCommands,
  type ProcessCommandsFake,
  renderProcessScreen,
} from './process-section-test-kit';

const MILESTONE_RUN = fakeRun({
  activations: [
    {
      activationId: 'milestone-1',
      taskId: null,
      step: 'marco',
      stepName: 'Análise',
      waiting: 'milestone',
      milestone: 'Em análise',
    },
  ],
});
const EXPIRED: CardCapacityWait = {
  columnId: 'review',
  milestone: 'Em análise',
  runId: 'run-1',
  since: '2026-12-12T10:00:00.000Z',
  deadline: '2026-12-13T10:00:00.000Z',
  state: 'expired',
};
const LANES: readonly BoardLane[] = [
  {
    id: 'review',
    title: 'Revisão',
    cards: [],
    cardCount: 2,
    wipLimit: 2,
    wipStrict: true,
  },
];
const RETRY_BUTTON = { name: 'Tentar de novo' };

function waitingCard(wait: CardCapacityWait): BoardCard {
  return {
    id: 'card-1',
    title: 'Pedido de compra',
    run: { runId: 'run-1', startPending: false },
    capacityWait: wait,
  };
}

/** O cartão como o `board` responde à nova tentativa: a espera de volta à fila. */
const RETRIED_CARD = { id: 'card-1' } as CardData;

interface ScreenParams {
  readonly wait?: CardCapacityWait;
  readonly cards?: Partial<CardApi>;
  readonly permissions?: readonly string[];
  readonly commands?: ProcessCommandsFake;
  readonly onAnnounce?: (text: string) => void;
}

function renderWaitingSection(params: ScreenParams = {}) {
  const {
    wait = EXPIRED,
    cards,
    permissions = ALL_PROCESS_PERMISSIONS,
    commands = fakeProcessCommands(),
    onAnnounce = vi.fn(),
  } = params;
  return renderProcessScreen({
    runs: fakeRunApi([MILESTONE_RUN]),
    cards,
    permissions,
    children: (
      <ProcessSection
        card={waitingCard(wait)}
        commands={commands}
        onOpenCard={vi.fn()}
        onAnnounce={onAnnounce}
        lanes={LANES}
      />
    ),
  });
}

describe('ProcessSection: espera por vaga', () => {
  it('mostra a coluna cheia com a ocupação e o limite, desde quando e o prazo, sem "Tentar de novo"', async () => {
    renderWaitingSection({ wait: { ...EXPIRED, state: 'waiting' } });

    expect(await screen.findByText('Aguardando vaga na coluna')).toBeTruthy();
    expect(
      screen.getByText(
        'O processo pediu ao quadro para levar o cartão ao marco "Em análise", e a coluna "Revisão" (2 de 2 cartões) está cheia.',
      ),
    ).toBeTruthy();
    expect(screen.getByText('Na fila desde:')).toBeTruthy();
    expect(screen.getByText('Prazo da espera:')).toBeTruthy();
    const deadline = document.querySelector(
      `time[datetime="${EXPIRED.deadline}"]`,
    );
    expect(deadline).not.toBeNull();
    expect(screen.queryByRole('button', RETRY_BUTTON)).toBeNull();
  });

  it('vencida, tenta de novo com a chave da intenção, relê o cartão e avisa', async () => {
    const retryCapacityWait = vi.fn<CardApi['retryCapacityWait']>(() =>
      Promise.resolve(succeeded(RETRIED_CARD)),
    );
    const commands = fakeProcessCommands();
    const onAnnounce = vi.fn();
    renderWaitingSection({
      cards: { retryCapacityWait },
      commands,
      onAnnounce,
    });

    expect(await screen.findByText('Vaga não abriu no prazo')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', RETRY_BUTTON));

    expect(
      await screen.findByText(
        'Espera por vaga de volta à fila, com prazo novo. Lendo o cartão de novo…',
      ),
    ).toBeTruthy();
    expect(retryCapacityWait).toHaveBeenCalledWith({
      workspaceId: expect.any(String),
      cardId: 'card-1',
      idempotencyKey: expect.any(String),
    });
    expect(commands.rereadCard).toHaveBeenCalledWith('card-1');
    expect(onAnnounce).toHaveBeenCalledWith(
      'Espera por vaga de volta à fila, com prazo novo.',
    );
  });

  it('mostra o envio e, na falha, a mensagem do quadro, repetindo a chave na nova tentativa', async () => {
    let answer: (
      value: Awaited<ReturnType<CardApi['retryCapacityWait']>>,
    ) => void = () => undefined;
    const retryCapacityWait = vi.fn<CardApi['retryCapacityWait']>(
      () =>
        new Promise((resolve) => {
          answer = resolve;
        }),
    );
    const commands = fakeProcessCommands();
    renderWaitingSection({ cards: { retryCapacityWait }, commands });

    fireEvent.click(await screen.findByRole('button', RETRY_BUTTON));
    expect(await screen.findByText('Enviando a nova tentativa…')).toBeTruthy();
    expect(
      (screen.getByRole('button', RETRY_BUTTON) as HTMLButtonElement).disabled,
    ).toBe(true);
    answer(failed({ kind: 'server', status: 502 }));

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).not.toBe('');
    expect(commands.rereadCard).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', RETRY_BUTTON));
    answer(failed({ kind: 'server', status: 502 }));

    await waitFor(() =>
      expect(
        (screen.getByRole('button', RETRY_BUTTON) as HTMLButtonElement)
          .disabled,
      ).toBe(false),
    );
    const keys = retryCapacityWait.mock.calls.map(
      ([retry]) => retry.idempotencyKey,
    );
    expect(keys).toHaveLength(2);
    expect(keys[0]).toBe(keys[1]);
  });

  it('relê o cartão quando a espera já não está vencida', async () => {
    const retryCapacityWait = vi.fn<CardApi['retryCapacityWait']>(() =>
      Promise.resolve(
        failed({
          kind: 'conflict',
          status: 409,
          problem: {
            type: 'capacity_wait_not_expired',
            title: 'Sem espera vencida',
            status: 409,
          },
        }),
      ),
    );
    const commands = fakeProcessCommands();
    renderWaitingSection({ cards: { retryCapacityWait }, commands });

    fireEvent.click(await screen.findByRole('button', RETRY_BUTTON));

    expect((await screen.findByRole('alert')).textContent).toContain(
      'A espera por vaga deste cartão não está vencida',
    );
    expect(commands.rereadCard).toHaveBeenCalledWith('card-1');
  });

  it('sem boards:update, mostra a falha sem "Tentar de novo"', async () => {
    renderWaitingSection({
      permissions: ['executions:read', 'tasks:complete'],
    });

    expect(await screen.findByText('Vaga não abriu no prazo')).toBeTruthy();
    expect(
      screen.getByText(
        'Quem pode alterar o quadro tenta de novo a espera; enquanto isso, o processo segue parado no marco.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('button', RETRY_BUTTON)).toBeNull();
  });
});
