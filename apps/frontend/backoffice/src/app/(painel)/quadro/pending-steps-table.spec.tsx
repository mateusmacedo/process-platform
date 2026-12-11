import { fireEvent, render, screen, within } from '@testing-library/react';

import { fakeTask } from '@/shared/api/task-api-fake';

import type { BoardCard, BoardLane } from './model/board';
import { type PendingStep, PendingStepsTable } from './pending-steps-table';

const CONTRACT: BoardCard = { id: 'c-1', title: 'Contrato Alfa', number: 7 };
const TODO: BoardLane = { id: 'todo', title: 'A fazer', cards: [CONTRACT] };

function steps(): PendingStep[] {
  return [
    {
      task: fakeTask({
        taskId: 'run-1.a-1',
        cardId: 'c-1',
        stepName: 'Revisar contrato',
        nodeKind: 'approval',
        openedAt: '2026-12-10T09:30:00.000Z',
      }),
      card: CONTRACT,
      lane: TODO,
      assignee: 'Ana',
    },
    {
      task: fakeTask({
        taskId: 'run-2.a-1',
        cardId: 'c-fora',
        stepName: 'Escolher fornecedor',
        nodeKind: 'decision',
        openedAt: 'não é data',
      }),
    },
  ];
}

function rows(): HTMLElement[] {
  return within(screen.getByRole('table')).getAllByRole('row').slice(1);
}

describe('PendingStepsTable', () => {
  it('mostra uma etapa por linha, com o cartão, a coluna, a etapa, o tipo, o responsável e desde quando', () => {
    render(
      <PendingStepsTable steps={steps()} keyPrefix="QD" onOpen={vi.fn()} />,
    );

    const [first, second] = rows();
    expect(first?.textContent).toContain('QD-7');
    expect(
      within(first as HTMLElement).getByText('Contrato Alfa'),
    ).toBeTruthy();
    expect(first?.textContent).toContain('A fazer');
    expect(first?.textContent).toContain('Aprovação');
    expect(first?.textContent).toContain('Ana');
    expect(first?.querySelector('time')?.getAttribute('dateTime')).toBe(
      '2026-12-10T09:30:00.000Z',
    );
    expect(second?.textContent).toContain('Cartão fora da tela');
    expect(second?.textContent).toContain('Decisão exclusiva');
    expect(second?.querySelector('time')?.textContent).toBe('');
  });

  it('abre o cartão pelo título e marca o botão para o foco voltar a ele', () => {
    const onOpen = vi.fn();
    render(
      <PendingStepsTable steps={steps()} keyPrefix="QD" onOpen={onOpen} />,
    );

    const title = screen.getByRole('button', { name: 'Contrato Alfa' });
    fireEvent.click(title);

    expect(onOpen).toHaveBeenCalledWith('c-1');
    expect(title.getAttribute('data-card-open')).toBe('c-1');
  });

  it('sem quem decide, não mostra a coluna de ações', () => {
    render(
      <PendingStepsTable steps={steps()} keyPrefix="QD" onOpen={vi.fn()} />,
    );

    expect(screen.queryByRole('columnheader', { name: 'Ações' })).toBeNull();
    expect(screen.queryByRole('button', { name: /Decidir/ })).toBeNull();
  });

  it('com quem decide, entrega a tarefa da linha ao botão "Decidir"', () => {
    const onDecide = vi.fn();
    render(
      <PendingStepsTable
        steps={steps()}
        keyPrefix="QD"
        onOpen={vi.fn()}
        onDecide={onDecide}
      />,
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Decidir: Escolher fornecedor' }),
    );

    expect(onDecide).toHaveBeenCalledWith(
      expect.objectContaining({ taskId: 'run-2.a-1' }),
    );
  });
});
