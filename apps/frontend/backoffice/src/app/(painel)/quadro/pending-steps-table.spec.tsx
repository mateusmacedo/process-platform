import { fireEvent, render, screen, within } from '@testing-library/react';

import { fakeTask } from '@/shared/api/task-api-fake';

import type { BoardCard, BoardLane } from './model/board';
import {
  type PendingStep,
  PendingStepsTable,
  type StepsViewer,
} from './pending-steps-table';

const CONTRACT: BoardCard = { id: 'c-1', title: 'Contrato Alfa', number: 7 };
const TODO: BoardLane = { id: 'todo', title: 'A fazer', cards: [CONTRACT] };

/** Quem olha: a pessoa `p-1`, que decide tarefas e não as distribui, sem a lista do espaço. */
const LOOKING: StepsViewer = {
  viewer: { personId: 'p-1', roles: null, completes: true, assigns: false },
  directory: null,
  now: new Date('2026-12-12T12:00:00.000Z'),
};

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
      <PendingStepsTable
        steps={steps()}
        keyPrefix="QD"
        onOpen={vi.fn()}
        looking={LOOKING}
      />,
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
      <PendingStepsTable
        steps={steps()}
        keyPrefix="QD"
        onOpen={onOpen}
        looking={LOOKING}
      />,
    );

    const title = screen.getByRole('button', { name: 'Contrato Alfa' });
    fireEvent.click(title);

    expect(onOpen).toHaveBeenCalledWith('c-1');
    expect(title.getAttribute('data-card-open')).toBe('c-1');
  });

  it('sem quem decide, não mostra a coluna de ações', () => {
    render(
      <PendingStepsTable
        steps={steps()}
        keyPrefix="QD"
        onOpen={vi.fn()}
        looking={LOOKING}
      />,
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
        looking={LOOKING}
      />,
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Decidir: Escolher fornecedor' }),
    );

    expect(onDecide).toHaveBeenCalledWith(
      expect.objectContaining({ taskId: 'run-2.a-1' }),
    );
  });

  it('mostra quem responde e o prazo na etapa, e um traço no lugar de decidir a etapa com outra pessoa', () => {
    const held: PendingStep = {
      task: fakeTask({
        taskId: 'run-3.a-1',
        stepName: 'Conferir nota',
        claim: { personId: 'p-2', claimedAt: '2026-12-12T10:00:00.000Z' },
      }),
      card: CONTRACT,
      lane: TODO,
    };
    render(
      <PendingStepsTable
        steps={[held]}
        keyPrefix="QD"
        onOpen={vi.fn()}
        onDecide={vi.fn()}
        looking={LOOKING}
      />,
    );

    const [row] = rows();
    expect(row?.textContent).toContain(
      'Responde: Qualquer membro · Com: Outra pessoa · Prazo: Sem prazo',
    );
    expect(screen.queryByRole('button', { name: /Decidir/ })).toBeNull();
    expect(row?.lastElementChild?.textContent).toBe('—');
  });

  it('mostra "Decidir" desabilitado na etapa bloqueada pela pausa, que a pessoa decidiria depois da retomada', () => {
    const paused: PendingStep = {
      task: fakeTask({
        taskId: 'run-4.a-1',
        stepName: 'Pagar',
        state: 'blocked',
      }),
      card: CONTRACT,
      lane: TODO,
    };
    render(
      <PendingStepsTable
        steps={[paused]}
        keyPrefix="QD"
        onOpen={vi.fn()}
        onDecide={vi.fn()}
        looking={LOOKING}
      />,
    );

    const decide = screen.getByRole('button', {
      name: 'Decidir: Pagar',
    }) as HTMLButtonElement;
    expect(decide.disabled).toBe(true);
  });
});
