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
import { settle } from './service-screen-test-kit';

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

async function chooseLaneAction(params: LaneMenuItemParams): Promise<void> {
  fireEvent.click(menuItem(params));
  await settle();
}

/** Pega o card pela alça, leva um passo para a direita e solta, como a pessoa faz pelo teclado. */
async function stepRightByKeyboard(title: string): Promise<void> {
  const handle = button(`Mover ${title}`);
  fireEvent.click(handle);
  await settle();
  fireEvent.keyDown(handle, { key: 'ArrowRight' });
  await settle();
  fireEvent.click(button(`Mover ${title}`));
  await settle();
}

describe('ServiceKanbanBoard: colunas ocultas e bloqueadas', () => {
  afterEach(() => localStorage.clear());

  it('oculta a coluna pelo menu e mostra de novo pela barra', async () => {
    await renderBoard(laneStateBoard());

    await chooseLaneAction({
      laneName: 'Em andamento',
      item: 'Ocultar coluna',
    });

    expect(laneNames()).toEqual(['A fazer', 'Concluído']);
    expect(announcement()).toBe('Coluna Em andamento oculta.');
    fireEvent.click(button('Colunas ocultas (1)'));
    await settle();
    fireEvent.click(button('Mostrar Em andamento'));
    await settle();
    expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']);
    expect(
      screen.queryByRole('button', { name: /^Colunas ocultas/ }),
    ).toBeNull();

    await chooseLaneAction({ laneName: 'A fazer', item: 'Ocultar coluna' });
    await chooseLaneAction({ laneName: 'Concluído', item: 'Ocultar coluna' });
    expect(
      menuItem({ laneName: 'Em andamento', item: 'Ocultar coluna' }).disabled,
    ).toBe(true);
    fireEvent.click(button('Colunas ocultas (2)'));
    await settle();
    fireEvent.click(button('Mostrar todas'));
    await settle();
    await waitFor(() =>
      expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']),
    );
  });

  it('move pelo teclado só entre as colunas visíveis, sem tirar a oculta do lugar', async () => {
    await renderBoard(laneStateBoard());
    await chooseLaneAction({
      laneName: 'Em andamento',
      item: 'Ocultar coluna',
    });

    await stepRightByKeyboard('Item A');

    expect(cardTitles('Concluído')).toEqual(['Item A']);
    fireEvent.click(button('Colunas ocultas (1)'));
    await settle();
    fireEvent.click(button('Mostrar Em andamento'));
    await settle();
    expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']);
    expect(cardTitles('Em andamento')).toEqual(['Item C']);
  });

  it('ao bloquear a coluna, trava os cards dela e tira "Adicionar card"; liberar desfaz', async () => {
    await renderBoard(laneStateBoard());

    await chooseLaneAction({
      laneName: 'Em andamento',
      item: 'Bloquear coluna',
    });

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
    expect(
      menuItem({ laneName: 'Em andamento', item: 'Excluir coluna' }).disabled,
    ).toBe(true);

    await chooseLaneAction({
      laneName: 'Em andamento',
      item: 'Liberar coluna',
    });
    expect(announcement()).toBe('Coluna Em andamento liberada.');
    expect(button('Mover Item C').disabled).toBe(false);
  });

  it('a coluna bloqueada não recebe card pelo teclado nem pelo arraste', async () => {
    await renderBoard(laneStateBoard());
    await chooseLaneAction({
      laneName: 'Em andamento',
      item: 'Bloquear coluna',
    });

    await stepRightByKeyboard('Item A');
    expect(cardTitles('Em andamento')).toEqual(['Item C']);

    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    expect(fireDrag({ kind: 'dragOver', element: lane('Em andamento') })).toBe(
      true,
    );
    fireDrag({ kind: 'dragEnd', element: cardItem('Item A') });
  });

  it('a coluna bloqueada não solta o card pelo painel: nem mover, nem arquivar', async () => {
    await renderBoard(laneStateBoard());
    await chooseLaneAction({
      laneName: 'Em andamento',
      item: 'Bloquear coluna',
    });
    openCard('Item C');
    await settle();

    fireEvent.change(within(detailsPanel()).getByLabelText('Coluna'), {
      target: { value: 'done' },
    });
    await settle();
    expect(
      screen.getByText(
        'A coluna Em andamento está bloqueada: libere a coluna para mudar os cards dela.',
      ),
    ).toBeTruthy();
    expect(cardTitles('Em andamento')).toEqual(['Item C']);

    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Arquivar card' }),
    );
    await settle();
    expect(cardTitles('Em andamento')).toEqual(['Item C']);
  });
});
