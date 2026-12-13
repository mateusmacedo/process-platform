import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakePending } from '@/shared/api/run-api-fake-rules';
import { fakeCompensationActivation } from '@/shared/api/run-compensation-fake';
import type { RunActivation } from '@/shared/api/run-contract';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';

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
const OTHER_PERSON: RunActivation = {
  activationId: 'token-2',
  taskId: 'run-1.a-2',
  step: 'step-2',
  stepName: 'Aprovar pagamento',
  waiting: 'person',
  milestone: null,
};
const COMPENSATION_TASK = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Desfazer: Revisar contrato',
  nodeKind: 'compensation',
  description: 'Cancelar a reserva no sistema de compras.',
});
const OTHER_TASK = fakeTask({
  taskId: 'run-1.a-2',
  step: 'step-2',
  stepName: 'Aprovar pagamento',
  nodeKind: 'approval',
});

function renderCancelling(activations: readonly RunActivation[]) {
  const tasks = fakeTaskApi([COMPENSATION_TASK, OTHER_TASK]);
  const onAnnounce = vi.fn();
  renderProcessScreen({
    runs: fakeRunApi([
      fakeRun({
        lifecycle: 'cancelling',
        pending: fakePending('cancel'),
        activations,
      }),
    ]),
    tasks,
    permissions: ALL_PROCESS_PERMISSIONS,
    children: (
      <ProcessSection
        card={RESERVED}
        commands={fakeProcessCommands()}
        onOpenCard={vi.fn()}
        onAnnounce={onAnnounce}
      />
    ),
  });
  return { tasks, onAnnounce };
}

function stepItem(stepName: string): HTMLElement {
  const item = screen.getByText(stepName).closest('li');
  if (item === null) {
    throw new Error(`A etapa "${stepName}" não está na lista de etapas.`);
  }
  return item;
}

function disabled(element: HTMLElement): boolean {
  return (element as HTMLButtonElement).disabled;
}

describe('ProcessSection: processo cancelado que desfaz etapas', () => {
  it('diz "Desfazendo etapas", com quantas faltam, e mostra a tarefa como "Desfazer: <etapa>"', async () => {
    renderCancelling([fakeCompensationActivation()]);

    expect(await screen.findByText('Desfazendo etapas')).toBeTruthy();
    expect(
      screen.getByText(
        'O processo foi cancelado e desfaz as etapas já concluídas, da última para a primeira. A desfazer agora: 1 etapa ("Desfazer: Revisar contrato").',
      ),
    ).toBeTruthy();
    const step = within(stepItem('Desfazer: Revisar contrato'));
    expect(
      step.getByText(
        /Compensação: a etapa foi concluída antes do cancelamento/,
      ),
    ).toBeTruthy();
  });

  it('deixa decidir a compensação mesmo com a execução em cancelamento e conclui a tarefa', async () => {
    const { tasks, onAnnounce } = renderCancelling([
      fakeCompensationActivation(),
    ]);

    const decide = await screen.findByRole('button', {
      name: 'Decidir a etapa',
    });
    expect(disabled(decide)).toBe(false);
    fireEvent.click(decide);
    const dialog = await screen.findByRole('dialog', {
      name: 'Desfazer: Revisar contrato',
    });
    expect(
      within(dialog).getByText('Cancelar a reserva no sistema de compras.'),
    ).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir compensação' }),
    );

    await waitFor(() => expect(tasks.decisions).toHaveLength(1));
    expect(tasks.decisions[0]).toMatchObject({
      taskId: 'run-1.a-1',
      action: 'complete',
    });
    await waitFor(() => expect(onAnnounce).toHaveBeenCalled());
  });

  it('continua travando a decisão das outras etapas e a delegação da compensação', async () => {
    renderCancelling([fakeCompensationActivation(), OTHER_PERSON]);

    await screen.findByText('Desfazendo etapas');
    const compensation = within(stepItem('Desfazer: Revisar contrato'));
    const other = within(stepItem('Aprovar pagamento'));

    expect(
      disabled(
        await compensation.findByRole('button', { name: 'Decidir a etapa' }),
      ),
    ).toBe(false);
    expect(
      disabled(
        await compensation.findByRole('button', {
          name: 'Delegar a um cartão filho',
        }),
      ),
    ).toBe(true);
    expect(
      disabled(await other.findByRole('button', { name: 'Decidir a etapa' })),
    ).toBe(true);
  });
});
