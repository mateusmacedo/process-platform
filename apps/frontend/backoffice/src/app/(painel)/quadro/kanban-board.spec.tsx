import { screen, waitFor, within } from '@testing-library/react';

import { announcement, cardItem, renderBoard } from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import { KANBAN_LANES } from './kanban-board-test-data';
import { cardTitles, lane, laneCount } from './lane-screen-test-kit';
import { createBoard } from './model/board-state';

/** As 3 colunas do quadro e a coluna automática dos arquivados. */
const LANE_AND_ARCHIVE_COUNT = 4;

function laneBody(laneName: string): HTMLElement {
  return within(lane(laneName)).getByRole('list').parentElement as HTMLElement;
}

/** O card ou a coluna mostra a marca visual dada; a marca do arraste não tem papel nem rótulo para o leitor de tela. */
interface HasMarkParams {
  readonly element: HTMLElement;
  readonly mark: string;
}

function hasMark({ element, mark }: HasMarkParams): boolean {
  return element.className.includes(mark);
}

describe('ServiceKanbanBoard: cards nas colunas', () => {
  beforeEach(async () => {
    await renderBoard({ board: createBoard({ lanes: KANBAN_LANES }) });
  });

  afterEach(() => localStorage.clear());

  it('mostra cada coluna com título, contador e os cards na ordem', () => {
    expect(screen.getAllByRole('region')).toHaveLength(LANE_AND_ARCHIVE_COUNT);
    expect(screen.getByRole('region', { name: 'Arquivados' })).toBeTruthy();
    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(laneCount({ laneName: 'A fazer', text: '2 cards' })).toBeTruthy();
    expect(
      laneCount({ laneName: 'Em andamento', text: '1 card' }),
    ).toBeTruthy();
    expect(screen.getByText('Descrição do A')).toBeTruthy();
  });

  it('mostra a coluna vazia com o aviso e o contador zerado', () => {
    const empty = within(lane('Concluído'));

    expect(empty.getByText('Nenhum card nesta coluna.')).toBeTruthy();
    expect(laneCount({ laneName: 'Concluído', text: '0 cards' })).toBeTruthy();
    expect(empty.queryByRole('list')).toBeNull();
  });

  it('leva o card para o fim de outra coluna ao arrastar e soltar', async () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    const target = within(lane('Em andamento')).getByRole('list');
    fireDrag({ kind: 'dragOver', element: target });
    fireDrag({ kind: 'drop', element: target });

    await waitFor(() =>
      expect(announcement()).toBe(
        'Item A solto: coluna Em andamento, posição 2 de 2.',
      ),
    );
    expect(cardTitles('A fazer')).toEqual(['Item B']);
    expect(cardTitles('Em andamento')).toEqual(['Item C', 'Item A']);
  });

  it('aceita o drop na coluna vazia', async () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item C') });
    fireDrag({
      kind: 'drop',
      element: screen.getByText('Nenhum card nesta coluna.'),
    });

    await waitFor(() => expect(cardTitles('Concluído')).toEqual(['Item C']));
    expect(
      laneCount({ laneName: 'Em andamento', text: '0 cards' }),
    ).toBeTruthy();
  });

  it('reordena na mesma coluna pela metade do card sob o ponteiro', async () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item B') });
    fireDrag({ kind: 'dragOver', element: cardItem('Item A'), clientY: -1 });

    expect(
      hasMark({
        element: cardItem('Item A'),
        mark: 'kanban-card--drop-before',
      }),
    ).toBe(true);

    fireDrag({ kind: 'drop', element: cardItem('Item A'), clientY: -1 });

    await waitFor(() =>
      expect(cardTitles('A fazer')).toEqual(['Item B', 'Item A']),
    );
  });

  it('desenha a linha de inserção só onde o drop muda o quadro', () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });

    expect(
      hasMark({ element: cardItem('Item A'), mark: 'kanban-card--dragging' }),
    ).toBe(true);

    fireDrag({ kind: 'dragOver', element: cardItem('Item A'), clientY: 1 });
    fireDrag({ kind: 'dragOver', element: cardItem('Item A'), clientY: 1 });

    expect(
      hasMark({
        element: cardItem('Item A'),
        mark: 'kanban-card--drop-before',
      }),
    ).toBe(false);
    expect(
      hasMark({
        element: cardItem('Item B'),
        mark: 'kanban-card--drop-before',
      }),
    ).toBe(false);
    expect(hasMark({ element: laneBody('A fazer'), mark: '--drop-end' })).toBe(
      false,
    );

    fireDrag({ kind: 'dragOver', element: cardItem('Item B'), clientY: 1 });

    expect(
      hasMark({
        element: laneBody('A fazer'),
        mark: 'kanban-lane__body--drop-end',
      }),
    ).toBe(true);
  });

  it('apaga a linha ao sair da coluna e encerra o arraste no dragend', () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    fireDrag({ kind: 'dragOver', element: cardItem('Item B'), clientY: 1 });
    fireDrag({
      kind: 'dragLeave',
      element: laneBody('A fazer'),
      relatedTarget: cardItem('Item B'),
    });

    expect(hasMark({ element: laneBody('A fazer'), mark: '--drop-end' })).toBe(
      true,
    );

    fireDrag({
      kind: 'dragLeave',
      element: laneBody('Em andamento'),
      relatedTarget: document.body,
    });

    expect(hasMark({ element: laneBody('A fazer'), mark: '--drop-end' })).toBe(
      true,
    );

    fireDrag({
      kind: 'dragLeave',
      element: laneBody('A fazer'),
      relatedTarget: document.body,
    });

    expect(hasMark({ element: laneBody('A fazer'), mark: '--drop-end' })).toBe(
      false,
    );

    fireDrag({ kind: 'dragEnd', element: cardItem('Item A') });

    expect(hasMark({ element: cardItem('Item A'), mark: '--dragging' })).toBe(
      false,
    );
  });

  it('não muda o quadro quando o card é solto no mesmo lugar', () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    fireDrag({ kind: 'drop', element: cardItem('Item A'), clientY: -1 });

    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(hasMark({ element: cardItem('Item A'), mark: '--dragging' })).toBe(
      false,
    );
  });

  it('recusa arraste que não começou num card, como o de um arquivo', () => {
    const target = within(lane('Em andamento')).getByRole('list');

    expect(fireDrag({ kind: 'dragOver', element: target })).toBe(true);
    expect(fireDrag({ kind: 'drop', element: target })).toBe(true);
    expect(cardTitles('Em andamento')).toEqual(['Item C']);
  });
});
