import { fireEvent, screen, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';

import type { BoardCard } from '../model/board';
import { DelegatedStepSection } from './delegated-step-section';
import { renderProcessScreen } from './process-section-test-kit';

const CHILD: BoardCard = {
  id: 'child-1',
  title: 'Cotação',
  delegatedTaskId: 'run-1.a-1',
};

describe('DelegatedStepSection', () => {
  it('não aparece no cartão que não executa etapa de outro', () => {
    renderProcessScreen({
      children: (
        <DelegatedStepSection
          card={{ id: 'card-9', title: 'Solto' }}
          onOpenCard={vi.fn()}
        />
      ),
    });

    expect(screen.queryByText('Etapa do processo')).toBeNull();
  });

  it('mostra a etapa delegada, abre o cartão dono e a decide pela rota do task', async () => {
    const tasks = fakeTaskApi([fakeTask({ cardId: 'card-1' })]);
    const onOpenCard = vi.fn();
    const onAnnounce = vi.fn();
    renderProcessScreen({
      tasks,
      children: (
        <DelegatedStepSection
          card={CHILD}
          onOpenCard={onOpenCard}
          onAnnounce={onAnnounce}
        />
      ),
    });

    expect(await screen.findByText('Revisar contrato')).toBeTruthy();
    expect(screen.getByText('Aberta: espera a decisão.')).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Abrir o cartão dono' }),
    );
    expect(onOpenCard).toHaveBeenCalledWith('card-1');

    fireEvent.click(screen.getByRole('button', { name: 'Decidir a etapa' }));
    fireEvent.click(
      await screen.findByRole('button', { name: 'Concluir etapa' }),
    );

    await waitFor(() =>
      expect(onAnnounce).toHaveBeenCalledWith(
        'Decisão gravada. O processo segue em instantes.',
      ),
    );
    expect(await screen.findByText('Decidida.')).toBeTruthy();
  });

  it('mostra a recusa anterior do processo e não oferece decidir sem tasks:complete', async () => {
    renderProcessScreen({
      tasks: fakeTaskApi([
        fakeTask({ rejection: 'O valor passa do limite da etapa.' }),
      ]),
      permissions: ['executions:read'],
      children: <DelegatedStepSection card={CHILD} onOpenCard={vi.fn()} />,
    });

    expect(
      await screen.findByText(/O valor passa do limite da etapa\./),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
  });

  it('com a leitura falhando, oferece a nova tentativa', async () => {
    const tasks = fakeTaskApi([fakeTask()]);
    tasks.failNext('viewTask', failed({ kind: 'server', status: 502 }));
    renderProcessScreen({
      tasks,
      children: <DelegatedStepSection card={CHILD} onOpenCard={vi.fn()} />,
    });

    expect(
      await screen.findByText(
        'Não foi possível ler a etapa que este cartão executa.',
      ),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /Tentar de novo/ }));

    expect(await screen.findByText('Revisar contrato')).toBeTruthy();
  });
});
