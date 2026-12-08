import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { announcement, cardItem, renderBoard } from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import type { Board } from './model/board';
import { boardProcess, processBoard } from './model/process-test-data';

/** Quadro com a coluna "Em andamento" protegida pelo vínculo que começa em "A fazer". */
function guardedBoard(): Board {
  const board = processBoard({
    todo: [{ id: 'a', title: 'Item A' }],
    doing: [{ id: 'c', title: 'Item C' }],
  });
  return {
    ...board,
    config: {
      ...board.config,
      startBindings: [
        {
          id: 'start-1',
          laneId: 'todo',
          process: boardProcess(),
          guardedLaneIds: ['doing'],
        },
      ],
    },
  };
}

function laneTitles(name: string): string[] {
  return within(screen.getByRole('region', { name }))
    .queryAllByRole('heading', { level: 3 })
    .map((heading) => heading.textContent ?? '');
}

const REFUSAL = /A coluna Em andamento é protegida/;

describe('ServiceKanbanBoard: mudança que as regras do quadro recusam', () => {
  afterEach(() => localStorage.clear());

  it('ao soltar o card recusado, mostra o motivo e não anuncia a soltura', async () => {
    const service = await renderBoard({ board: guardedBoard() });

    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    const target = within(
      screen.getByRole('region', { name: 'Em andamento' }),
    ).getByRole('list');
    fireDrag({ kind: 'dragOver', element: target });
    fireDrag({ kind: 'drop', element: target });

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toMatch(REFUSAL),
    );
    expect(laneTitles('A fazer')).toEqual(['Item A']);
    expect(announcement()).not.toMatch(/solto/);
    expect(service.calls.map((call) => call.method)).not.toContain('moveCard');
  });

  it('no passo pelo teclado recusado, mostra o motivo e não anuncia o passo', async () => {
    await renderBoard({ board: guardedBoard() });
    const handle = screen.getByRole('button', { name: 'Mover Item A' });
    fireEvent.click(handle);
    const grabbed = announcement();

    fireEvent.keyDown(handle, { key: 'ArrowRight' });

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toMatch(REFUSAL),
    );
    expect(laneTitles('A fazer')).toEqual(['Item A']);
    expect(announcement()).toBe(grabbed);
  });
});
