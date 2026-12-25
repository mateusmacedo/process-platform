import { screen, within } from '@testing-library/react';

import {
  FAKE_MESSAGE,
  fakeMessageActivation,
  fakeMessageSubscription,
  fakeRun,
  fakeRunApi,
} from '@/shared/api/run-api-fake';
import type { RunData } from '@/shared/api/run-contract';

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
const DUE_AT = '2026-12-12T09:00:00.000Z';

function renderSection(
  overrides: Partial<RunData>,
  permissions: readonly string[] = ALL_PROCESS_PERMISSIONS,
) {
  const run = fakeRun({ activations: [fakeMessageActivation()], ...overrides });
  renderProcessScreen({
    runs: fakeRunApi([run]),
    permissions,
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

async function waitingStep(): Promise<HTMLElement> {
  await screen.findByText('Aguardando uma mensagem');
  const item = screen.getByText('Receber o pedido').closest('li');
  if (item === null) {
    throw new Error('A etapa não está na lista de etapas.');
  }
  return item;
}

describe('ProcessSection: etapa que espera uma mensagem', () => {
  it('diz a mensagem e o prazo e leva ao diagrama para registrá-la', async () => {
    renderSection({
      activations: [fakeMessageActivation({ dueAt: DUE_AT })],
      messageSubscriptions: [fakeMessageSubscription()],
    });

    const step = await waitingStep();
    expect(
      within(step).getByText(/Aguarda a mensagem "pedido\.recebido"\. Prazo:/),
    ).toBeTruthy();
    expect(screen.getByText('Prazo da mensagem:')).toBeTruthy();
    expect(
      screen.getByText(/Para registrá-la à mão, abra o diagrama/),
    ).toBeTruthy();
    expect(within(step).queryByRole('button')).toBeNull();
  });

  it('sem executions:manage, só diz que a etapa segue quando a mensagem chegar', async () => {
    renderSection({ messageSubscriptions: [fakeMessageSubscription()] }, [
      'executions:read',
      'tasks:complete',
    ]);

    await waitingStep();
    expect(
      screen.getByText('Aguarde: a etapa segue quando a mensagem chegar.'),
    ).toBeTruthy();
  });

  it('só mostra na etapa as mensagens dela', async () => {
    renderSection({
      messageSubscriptions: [
        fakeMessageSubscription(),
        fakeMessageSubscription({
          activationId: 'token-9',
          messageName: 'de.outra.etapa',
        }),
      ],
    });

    const step = await waitingStep();
    expect(within(step).getByText(/Aguarda/).textContent).toContain(
      FAKE_MESSAGE,
    );
    expect(within(step).queryByText(/de\.outra\.etapa/)).toBeNull();
  });

  it('sem o detalhe da espera, diz só que a etapa está em espera', async () => {
    renderSection({ messageSubscriptions: [] });

    expect(
      within(await waitingStep()).getByText('Etapa em espera.'),
    ).toBeTruthy();
  });
});
