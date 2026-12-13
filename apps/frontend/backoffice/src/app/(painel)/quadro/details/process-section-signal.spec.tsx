import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  fakeRun,
  fakeRunApi,
  fakeSignalActivation,
} from '@/shared/api/run-api-fake';
import { runRefusal } from '@/shared/api/run-api-fake-rules';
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
const REGISTER = { name: 'Registrar sinal' };
const DONE =
  'Sinal registrado. A etapa segue quando o processo aplicar o sinal.';

interface ScreenParams {
  readonly run?: RunData;
  readonly permissions?: readonly string[];
  readonly onAnnounce?: (text: string) => void;
}

function renderSignalSection(params: ScreenParams = {}) {
  const {
    run = fakeRun({ activations: [fakeSignalActivation()] }),
    permissions = ALL_PROCESS_PERMISSIONS,
    onAnnounce = vi.fn(),
  } = params;
  const runs = fakeRunApi([run]);
  renderProcessScreen({
    runs,
    permissions,
    children: (
      <ProcessSection
        card={RESERVED}
        commands={fakeProcessCommands()}
        onOpenCard={vi.fn()}
        onAnnounce={onAnnounce}
      />
    ),
  });
  return { runs, onAnnounce };
}

function stepItem(stepName: string): HTMLElement {
  const item = screen.getByText(stepName).closest('li');
  if (item === null) {
    throw new Error(`A etapa "${stepName}" não está na lista de etapas.`);
  }
  return item;
}

describe('ProcessSection: etapa que espera um sinal', () => {
  it('diz o evento esperado, o prazo e que o sinal se registra na etapa', async () => {
    renderSignalSection({
      run: fakeRun({
        activations: [
          fakeSignalActivation({ dueAt: '2026-12-12T09:00:00.000Z' }),
        ],
      }),
    });

    expect(await screen.findByText('Aguardando um sinal')).toBeTruthy();
    expect(
      screen.getByText(
        'A etapa "Aguardar o pagamento" espera o evento "pagamento-confirmado".',
      ),
    ).toBeTruthy();
    expect(screen.getByText('Prazo do sinal:')).toBeTruthy();
    expect(
      screen.getByText('Registre o sinal na etapa quando o evento acontecer.'),
    ).toBeTruthy();
    const step = within(stepItem('Aguardar o pagamento'));
    expect(
      step.getByText(/Espera o evento "pagamento-confirmado"\. Prazo:/),
    ).toBeTruthy();
  });

  it('registra o sinal pelo diálogo, avisa e lê a execução de novo', async () => {
    const { runs, onAnnounce } = renderSignalSection();

    await screen.findByText('Aguardando um sinal');
    fireEvent.click(
      within(stepItem('Aguardar o pagamento')).getByRole('button', REGISTER),
    );
    const dialog = await screen.findByRole('dialog', REGISTER);
    expect(within(dialog).getByText('pagamento-confirmado')).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', REGISTER));

    await waitFor(() => expect(onAnnounce).toHaveBeenCalledWith(DONE));
    expect(runs.signals).toMatchObject([
      {
        runId: 'run-1',
        activationId: 'token-3',
        eventName: 'pagamento-confirmado',
      },
    ]);
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('mostra no diálogo a recusa do serviço e não avisa', async () => {
    const { runs, onAnnounce } = renderSignalSection();
    runs.failNext(
      'sendSignal',
      runRefusal({ status: 409, code: 'activation_not_waiting' }),
    );

    await screen.findByText('Aguardando um sinal');
    fireEvent.click(
      within(stepItem('Aguardar o pagamento')).getByRole('button', REGISTER),
    );
    const dialog = await screen.findByRole('dialog', REGISTER);
    fireEvent.click(within(dialog).getByRole('button', REGISTER));

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'A etapa não espera mais este evento.',
    );
    expect(onAnnounce).not.toHaveBeenCalled();
  });

  it('com a execução pausada, ainda oferece o registro: o processo aplica o sinal na retomada', async () => {
    renderSignalSection({
      run: fakeRun({
        lifecycle: 'paused',
        activations: [fakeSignalActivation()],
      }),
    });

    expect(await screen.findByText('Processo pausado')).toBeTruthy();
    expect(
      within(stepItem('Aguardar o pagamento')).getByRole('button', REGISTER),
    ).toBeTruthy();
  });

  it('sem executions:manage, mostra a espera e manda procurar quem registra o sinal', async () => {
    renderSignalSection({ permissions: ['executions:read', 'tasks:complete'] });

    expect(await screen.findByText('Aguardando um sinal')).toBeTruthy();
    expect(
      screen.getByText(
        'Quem pode gerir execuções neste espaço registra o sinal da etapa.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('button', REGISTER)).toBeNull();
  });

  it('em cancelamento, não oferece o registro', async () => {
    renderSignalSection({
      run: fakeRun({
        lifecycle: 'cancelling',
        activations: [fakeSignalActivation()],
      }),
    });

    expect(await screen.findByText('Cancelamento pedido')).toBeTruthy();
    expect(screen.queryByRole('button', REGISTER)).toBeNull();
  });

  it('sem o identificador da ativação, só diz que a etapa está em espera', async () => {
    renderSignalSection({
      run: fakeRun({
        activations: [fakeSignalActivation({ activationId: '' })],
      }),
    });

    await screen.findByText('Aguardando um sinal');

    expect(
      within(stepItem('Aguardar o pagamento')).getByText('Etapa em espera.'),
    ).toBeTruthy();
    expect(screen.queryByRole('button', REGISTER)).toBeNull();
  });
});
