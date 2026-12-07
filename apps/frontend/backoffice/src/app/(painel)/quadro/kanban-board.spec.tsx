import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { announcement, cardItem, renderBoard } from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import { cardTitles, lane, laneCount } from './lane-screen-test-kit';
import type { BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { settle } from './service-screen-test-kit';

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A', description: 'Descrição do A' },
      { id: 'b', title: 'Item B' },
    ],
  },
  { id: 'doing', title: 'Em andamento', cards: [{ id: 'c', title: 'Item C' }] },
  { id: 'done', title: 'Concluído', cards: [] },
];

/** As 3 colunas do quadro e a coluna automática dos arquivados. */
const LANE_AND_ARCHIVE_COUNT = 4;

function laneBody(laneName: string): HTMLElement {
  return within(lane(laneName)).getByRole('list').parentElement as HTMLElement;
}

function handle(title: string): HTMLElement {
  return screen.getByRole('button', { name: `Mover ${title}` });
}

/** O card ou a coluna mostra a marca visual dada; a marca do arraste não tem papel nem rótulo para o leitor de tela. */
function hasMark(element: HTMLElement, mark: string): boolean {
  return element.className.includes(mark);
}

describe('ServiceKanbanBoard: cards nas colunas', () => {
  beforeEach(async () => {
    await renderBoard(createBoard({ lanes }));
  });

  afterEach(() => localStorage.clear());

  it('mostra cada coluna com título, contador e os cards na ordem', () => {
    expect(screen.getAllByRole('region')).toHaveLength(LANE_AND_ARCHIVE_COUNT);
    expect(screen.getByRole('region', { name: 'Arquivados' })).toBeTruthy();
    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(laneCount('A fazer', '2 cards')).toBeTruthy();
    expect(laneCount('Em andamento', '1 card')).toBeTruthy();
    expect(screen.getByText('Descrição do A')).toBeTruthy();
  });

  it('mostra a coluna vazia com o aviso e o contador zerado', () => {
    const empty = within(lane('Concluído'));

    expect(empty.getByText('Nenhum card nesta coluna.')).toBeTruthy();
    expect(laneCount('Concluído', '0 cards')).toBeTruthy();
    expect(empty.queryByRole('list')).toBeNull();
  });

  it('leva o card para o fim de outra coluna ao arrastar e soltar', async () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    const target = within(lane('Em andamento')).getByRole('list');
    fireDrag({ kind: 'dragOver', element: target });
    fireDrag({ kind: 'drop', element: target });
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Item B']);
    expect(cardTitles('Em andamento')).toEqual(['Item C', 'Item A']);
    expect(announcement()).toBe(
      'Item A solto: coluna Em andamento, posição 2 de 2.',
    );
  });

  it('aceita o drop na coluna vazia', async () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item C') });
    fireDrag({
      kind: 'drop',
      element: screen.getByText('Nenhum card nesta coluna.'),
    });
    await settle();

    expect(cardTitles('Concluído')).toEqual(['Item C']);
    expect(laneCount('Em andamento', '0 cards')).toBeTruthy();
  });

  it('reordena na mesma coluna pela metade do card sob o ponteiro', async () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item B') });
    fireDrag({ kind: 'dragOver', element: cardItem('Item A'), clientY: -1 });

    expect(hasMark(cardItem('Item A'), 'kanban-card--drop-before')).toBe(true);

    fireDrag({ kind: 'drop', element: cardItem('Item A'), clientY: -1 });
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Item B', 'Item A']);
  });

  it('desenha a linha de inserção só onde o drop muda o quadro', () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });

    expect(hasMark(cardItem('Item A'), 'kanban-card--dragging')).toBe(true);

    fireDrag({ kind: 'dragOver', element: cardItem('Item A'), clientY: 1 });
    fireDrag({ kind: 'dragOver', element: cardItem('Item A'), clientY: 1 });

    expect(hasMark(cardItem('Item A'), 'kanban-card--drop-before')).toBe(false);
    expect(hasMark(cardItem('Item B'), 'kanban-card--drop-before')).toBe(false);
    expect(hasMark(laneBody('A fazer'), '--drop-end')).toBe(false);

    fireDrag({ kind: 'dragOver', element: cardItem('Item B'), clientY: 1 });

    expect(hasMark(laneBody('A fazer'), 'kanban-lane__body--drop-end')).toBe(
      true,
    );
  });

  it('apaga a linha ao sair da coluna e encerra o arraste no dragend', () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    fireDrag({ kind: 'dragOver', element: cardItem('Item B'), clientY: 1 });
    fireDrag({
      kind: 'dragLeave',
      element: laneBody('A fazer'),
      relatedTarget: cardItem('Item B'),
    });

    expect(hasMark(laneBody('A fazer'), '--drop-end')).toBe(true);

    fireDrag({
      kind: 'dragLeave',
      element: laneBody('Em andamento'),
      relatedTarget: document.body,
    });

    expect(hasMark(laneBody('A fazer'), '--drop-end')).toBe(true);

    fireDrag({
      kind: 'dragLeave',
      element: laneBody('A fazer'),
      relatedTarget: document.body,
    });

    expect(hasMark(laneBody('A fazer'), '--drop-end')).toBe(false);

    fireDrag({ kind: 'dragEnd', element: cardItem('Item A') });

    expect(hasMark(cardItem('Item A'), '--dragging')).toBe(false);
  });

  it('não muda o quadro quando o card é solto no mesmo lugar', async () => {
    fireDrag({ kind: 'dragStart', element: cardItem('Item A') });
    fireDrag({ kind: 'drop', element: cardItem('Item A'), clientY: -1 });
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(hasMark(cardItem('Item A'), '--dragging')).toBe(false);
  });

  it('recusa arraste que não começou num card, como o de um arquivo', async () => {
    const target = within(lane('Em andamento')).getByRole('list');

    expect(fireDrag({ kind: 'dragOver', element: target })).toBe(true);
    expect(fireDrag({ kind: 'drop', element: target })).toBe(true);
    await settle();
    expect(cardTitles('Em andamento')).toEqual(['Item C']);
  });

  it('pega, move com as setas e solta o card pelo teclado', async () => {
    act(() => handle('Item A').focus());
    fireEvent.click(handle('Item A'));

    expect(handle('Item A').getAttribute('aria-pressed')).toBe('true');
    expect(announcement()).toBe('Item A pego: coluna A fazer, posição 1 de 2.');

    fireEvent.keyDown(handle('Item A'), { key: 'ArrowDown' });
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Item B', 'Item A']);
    expect(announcement()).toBe('Item A: coluna A fazer, posição 2 de 2.');

    fireEvent.keyDown(handle('Item A'), { key: 'ArrowRight' });
    await settle();

    expect(cardTitles('Em andamento')).toEqual(['Item C', 'Item A']);
    expect(document.activeElement).toBe(handle('Item A'));

    fireEvent.click(handle('Item A'));
    await settle();

    expect(handle('Item A').getAttribute('aria-pressed')).toBe('false');
    expect(announcement()).toBe(
      'Item A solto: coluna Em andamento, posição 2 de 2.',
    );
  });

  it('desfaz o movimento com Esc e devolve o foco à alça', async () => {
    act(() => handle('Item A').focus());
    fireEvent.click(handle('Item A'));
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowRight' });
    await settle();
    fireEvent.keyDown(handle('Item A'), { key: 'Escape' });
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(cardTitles('Em andamento')).toEqual(['Item C']);
    expect(document.activeElement).toBe(handle('Item A'));
    expect(handle('Item A').getAttribute('aria-pressed')).toBe('false');
    expect(announcement()).toBe(
      'Movimento cancelado. Item A voltou para coluna A fazer, posição 1 de 2.',
    );
  });

  it('ignora teclado e foco sem card pego e passos além da ponta da coluna', async () => {
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowDown' });
    fireEvent.keyDown(handle('Item A'), { key: 'Escape' });
    fireEvent.blur(handle('Item A'));
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);

    fireEvent.click(handle('Item A'));
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowUp' });
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowLeft' });
    fireEvent.keyDown(handle('Item A'), { key: 'a' });
    await settle();

    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(announcement()).toBe('Item A pego: coluna A fazer, posição 1 de 2.');
  });

  it('troca o card pego quando outra alça é acionada', () => {
    fireEvent.click(handle('Item A'));
    fireEvent.click(handle('Item C'));

    expect(handle('Item A').getAttribute('aria-pressed')).toBe('false');
    expect(handle('Item C').getAttribute('aria-pressed')).toBe('true');
  });

  it('mantém o card pego enquanto o foco continua na alça dele', async () => {
    act(() => handle('Item A').focus());
    fireEvent.click(handle('Item A'));
    fireEvent.blur(handle('Item A'));
    await act(async () => undefined);

    expect(handle('Item A').getAttribute('aria-pressed')).toBe('true');
  });

  it('solta o card quando o foco sai da alça', async () => {
    act(() => handle('Item A').focus());
    fireEvent.click(handle('Item A'));
    act(() => handle('Item B').focus());

    await waitFor(() =>
      expect(handle('Item A').getAttribute('aria-pressed')).toBe('false'),
    );
  });

  it('solta o card pego pelo teclado quando um arraste começa', () => {
    fireEvent.click(handle('Item A'));
    fireDrag({ kind: 'dragStart', element: cardItem('Item B') });

    expect(handle('Item A').getAttribute('aria-pressed')).toBe('false');
  });
});
