import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  announcement,
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import { cardTitles, lane, laneNames } from './lane-screen-test-kit';
import {
  type LaneMenuItemParams,
  laneStateBoard,
  menuItem,
} from './lane-state-test-kit';
import { readingsDone } from './service-screen-test-kit';

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

function chooseLaneAction(params: LaneMenuItemParams): void {
  fireEvent.click(menuItem(params));
}

/** Pega o card pela alça, leva um passo para a direita e solta, como a pessoa faz pelo teclado. */
function stepRightByKeyboard(title: string): void {
  const handle = button(`Mover ${title}`);
  fireEvent.click(handle);
  fireEvent.keyDown(handle, { key: 'ArrowRight' });
  fireEvent.click(button(`Mover ${title}`));
}

describe('ServiceKanbanBoard: colunas ocultas e bloqueadas', () => {
  afterEach(() => localStorage.clear());

  it('oculta a coluna pelo menu e mostra de novo pela barra', async () => {
    await renderBoard({ board: laneStateBoard() });

    chooseLaneAction({ laneName: 'Em andamento', item: 'Ocultar coluna' });

    await waitFor(() => {
      expect(laneNames()).toEqual(['A fazer', 'Concluído']);
      expect(announcement()).toBe('Coluna Em andamento oculta.');
    });
    fireEvent.click(button('Colunas ocultas (1)'));
    fireEvent.click(button('Mostrar Em andamento'));
    await waitFor(() => {
      expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']);
      expect(
        screen.queryByRole('button', { name: /^Colunas ocultas/ }),
      ).toBeNull();
    });

    chooseLaneAction({ laneName: 'A fazer', item: 'Ocultar coluna' });
    chooseLaneAction({ laneName: 'Concluído', item: 'Ocultar coluna' });
    await waitFor(() => expect(laneNames()).toEqual(['Em andamento']));
    expect(
      menuItem({ laneName: 'Em andamento', item: 'Ocultar coluna' }).disabled,
    ).toBe(true);
    fireEvent.click(button('Colunas ocultas (2)'));
    fireEvent.click(button('Mostrar todas'));
    await waitFor(() =>
      expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']),
    );
  });

  it('move pelo teclado só entre as colunas visíveis, sem tirar a oculta do lugar', async () => {
    await renderBoard({ board: laneStateBoard() });
    chooseLaneAction({ laneName: 'Em andamento', item: 'Ocultar coluna' });
    await waitFor(() => expect(laneNames()).toEqual(['A fazer', 'Concluído']));

    stepRightByKeyboard('Item A');

    await waitFor(() => expect(cardTitles('Concluído')).toEqual(['Item A']));
    fireEvent.click(button('Colunas ocultas (1)'));
    fireEvent.click(button('Mostrar Em andamento'));
    await waitFor(() => {
      expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']);
      expect(cardTitles('Em andamento')).toEqual(['Item C']);
    });
  });

  it('ao bloquear a coluna, trava os cards dela e tira "Adicionar card"; liberar desfaz', async () => {
    await renderBoard({ board: laneStateBoard() });

    chooseLaneAction({ laneName: 'Em andamento', item: 'Bloquear coluna' });

    await waitFor(() => {
      expect(announcement()).toBe('Coluna Em andamento bloqueada.');
      expect(
        within(lane('Em andamento')).getByText('Coluna bloqueada'),
      ).toBeTruthy();
      expect(button('Mover Item C').disabled).toBe(true);
      expect(cardItem('Item C').getAttribute('draggable')).toBe('false');
      expect(
        within(lane('Em andamento')).queryByRole('button', {
          name: 'Adicionar card',
        }),
      ).toBeNull();
    });
    expect(
      menuItem({ laneName: 'Em andamento', item: 'Excluir coluna' }).disabled,
    ).toBe(true);

    chooseLaneAction({ laneName: 'Em andamento', item: 'Liberar coluna' });
    await waitFor(() => {
      expect(announcement()).toBe('Coluna Em andamento liberada.');
      expect(button('Mover Item C').disabled).toBe(false);
    });
  });

  it('a coluna bloqueada não recebe card pelo teclado nem pelo arraste', async () => {
    await renderBoard({ board: laneStateBoard() });
    chooseLaneAction({ laneName: 'Em andamento', item: 'Bloquear coluna' });
    await waitFor(() =>
      expect(announcement()).toBe('Coluna Em andamento bloqueada.'),
    );

    stepRightByKeyboard('Item A');
    expect(cardTitles('Em andamento')).toEqual(['Item C']);

    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    expect(fireDrag({ kind: 'dragOver', element: lane('Em andamento') })).toBe(
      true,
    );
    fireDrag({ kind: 'dragEnd', element: cardItem('Item A') });
  });

  it('a coluna bloqueada não solta o card pelo painel: nem mover, nem arquivar', async () => {
    await renderBoard({ board: laneStateBoard() });
    chooseLaneAction({ laneName: 'Em andamento', item: 'Bloquear coluna' });
    await waitFor(() =>
      expect(announcement()).toBe('Coluna Em andamento bloqueada.'),
    );
    openCard('Item C');
    await readingsDone();

    fireEvent.change(within(detailsPanel()).getByLabelText('Coluna'), {
      target: { value: 'done' },
    });
    expect(
      await screen.findByText(
        'A coluna Em andamento está bloqueada: libere a coluna para mudar os cards dela.',
      ),
    ).toBeTruthy();
    expect(cardTitles('Em andamento')).toEqual(['Item C']);

    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Arquivar card' }),
    );
    expect(cardTitles('Em andamento')).toEqual(['Item C']);
  });
});
