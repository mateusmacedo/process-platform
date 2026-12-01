import { fireEvent, screen, within } from '@testing-library/react';

import { fireDrag } from './drag-test-utils';
import type { Board } from './model/board';
import { boardProcess, processBoard } from './model/process-test-data';
import {
  announcement,
  cardItem,
  renderStoredBoard,
} from './stored-board-test-kit';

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

describe('KanbanBoard: mudança que as regras do quadro recusam', () => {
  afterEach(() => localStorage.clear());

  it('ao soltar o card recusado, mostra o motivo e não anuncia a soltura', async () => {
    await renderStoredBoard(guardedBoard());

    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    const target = within(
      screen.getByRole('region', { name: 'Em andamento' }),
    ).getByRole('list');
    fireDrag({ kind: 'dragOver', element: target });
    fireDrag({ kind: 'drop', element: target });

    expect(laneTitles('A fazer')).toEqual(['Item A']);
    expect(screen.getByRole('alert').textContent).toMatch(REFUSAL);
    expect(announcement()).not.toMatch(/solto/);
  });

  it('no passo pelo teclado recusado, mostra o motivo e não anuncia o passo', async () => {
    await renderStoredBoard(guardedBoard());
    const handle = screen.getByRole('button', { name: 'Mover Item A' });
    fireEvent.click(handle);
    const grabbed = announcement();

    fireEvent.keyDown(handle, { key: 'ArrowRight' });

    expect(laneTitles('A fazer')).toEqual(['Item A']);
    expect(screen.getByRole('alert').textContent).toMatch(REFUSAL);
    expect(announcement()).toBe(grabbed);
  });
});
