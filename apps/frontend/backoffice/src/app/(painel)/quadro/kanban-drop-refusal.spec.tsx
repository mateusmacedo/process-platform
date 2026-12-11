import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { announcement, cardItem, renderBoard } from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import type { Board } from './model/board';
import { testBoard } from './model/board-test-data';
import type { FakeBoardService } from './store/board-service-test-kit';

/** Quadro com o card "Item A" em "A fazer" e o "Item C" em "Em andamento". */
function guardedBoard(): Board {
  return testBoard({
    todo: [{ id: 'a', title: 'Item A' }],
    doing: [{ id: 'c', title: 'Item C' }],
  });
}

/** O `board` recusa o próximo movimento: a coluna é protegida pelo vínculo, e o card pode começar o processo. */
function guardNextMove(service: FakeBoardService) {
  service.failNext({
    method: 'moveCard',
    failure: {
      kind: 'conflict',
      status: 409,
      code: 'card_guarded_column',
      allowedActions: ['start_run'],
    },
  });
}

function laneTitles(name: string): string[] {
  return within(screen.getByRole('region', { name }))
    .queryAllByRole('heading', { level: 3 })
    .map((heading) => heading.textContent ?? '');
}

const REFUSAL =
  /A coluna é protegida pelo processo vinculado.*O que dá para fazer: iniciar o processo no painel do cartão\./;

describe('ServiceKanbanBoard: arraste que a coluna protegida recusa', () => {
  afterEach(() => localStorage.clear());

  it('ao soltar o card recusado, mostra o motivo, a ação disponível e devolve o card', async () => {
    const service = await renderBoard({ board: guardedBoard() });
    guardNextMove(service);

    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    const target = within(
      screen.getByRole('region', { name: 'Em andamento' }),
    ).getByRole('list');
    fireDrag({ kind: 'dragOver', element: target });
    fireDrag({ kind: 'drop', element: target });

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toMatch(REFUSAL),
    );
    await waitFor(() => expect(laneTitles('A fazer')).toEqual(['Item A']));
  });

  it('no passo pelo teclado recusado, mostra o motivo e a ação disponível', async () => {
    const service = await renderBoard({ board: guardedBoard() });
    guardNextMove(service);
    const handle = screen.getByRole('button', { name: 'Mover Item A' });
    fireEvent.click(handle);
    const grabbed = announcement();

    fireEvent.keyDown(handle, { key: 'ArrowRight' });

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toMatch(REFUSAL),
    );
    await waitFor(() => expect(laneTitles('A fazer')).toEqual(['Item A']));
    expect(grabbed).not.toBe('');
  });
});
