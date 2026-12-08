import { act, fireEvent, screen, waitFor } from '@testing-library/react';

import { announcement, cardItem, renderBoard } from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import { KANBAN_LANES } from './kanban-board-test-data';
import { cardTitles } from './lane-screen-test-kit';
import { createBoard } from './model/board-state';

function handle(title: string): HTMLElement {
  return screen.getByRole('button', { name: `Mover ${title}` });
}

/**
 * Espera a alça decidir, depois de perder o foco, se solta o card.
 *
 * WHY: a alça decide numa microtarefa (`queueMicrotask` em `use-keyboard-move.ts`), e a fila de microtarefas é FIFO:
 * a microtarefa agendada aqui só roda depois da decisão. Quando o card continua pego, a tela não muda, então não há
 * o que o `waitFor` esperar.
 */
async function blurDecided(): Promise<void> {
  await act(async () => {
    await new Promise<void>((resolve) => queueMicrotask(resolve));
  });
}

describe('ServiceKanbanBoard: cards pelo teclado', () => {
  beforeEach(async () => {
    await renderBoard({ board: createBoard({ lanes: KANBAN_LANES }) });
  });

  afterEach(() => localStorage.clear());

  it('pega, move com as setas e solta o card pelo teclado', async () => {
    act(() => handle('Item A').focus());
    fireEvent.click(handle('Item A'));

    expect(handle('Item A').getAttribute('aria-pressed')).toBe('true');
    expect(announcement()).toBe('Item A pego: coluna A fazer, posição 1 de 2.');

    fireEvent.keyDown(handle('Item A'), { key: 'ArrowDown' });

    await waitFor(() =>
      expect(announcement()).toBe('Item A: coluna A fazer, posição 2 de 2.'),
    );
    expect(cardTitles('A fazer')).toEqual(['Item B', 'Item A']);

    fireEvent.keyDown(handle('Item A'), { key: 'ArrowRight' });

    await waitFor(() => {
      expect(cardTitles('Em andamento')).toEqual(['Item C', 'Item A']);
      expect(document.activeElement).toBe(handle('Item A'));
    });

    fireEvent.click(handle('Item A'));

    await waitFor(() =>
      expect(announcement()).toBe(
        'Item A solto: coluna Em andamento, posição 2 de 2.',
      ),
    );
    expect(handle('Item A').getAttribute('aria-pressed')).toBe('false');
  });

  it('desfaz o movimento com Esc e devolve o foco à alça', async () => {
    act(() => handle('Item A').focus());
    fireEvent.click(handle('Item A'));
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowRight' });
    await waitFor(() =>
      expect(cardTitles('Em andamento')).toEqual(['Item A', 'Item C']),
    );
    fireEvent.keyDown(handle('Item A'), { key: 'Escape' });

    await waitFor(() =>
      expect(announcement()).toBe(
        'Movimento cancelado. Item A voltou para coluna A fazer, posição 1 de 2.',
      ),
    );
    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(cardTitles('Em andamento')).toEqual(['Item C']);
    expect(document.activeElement).toBe(handle('Item A'));
    expect(handle('Item A').getAttribute('aria-pressed')).toBe('false');
  });

  it('ignora teclado e foco sem card pego e passos além da ponta da coluna', () => {
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowDown' });
    fireEvent.keyDown(handle('Item A'), { key: 'Escape' });
    fireEvent.blur(handle('Item A'));

    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);

    fireEvent.click(handle('Item A'));
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowUp' });
    fireEvent.keyDown(handle('Item A'), { key: 'ArrowLeft' });
    fireEvent.keyDown(handle('Item A'), { key: 'a' });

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
    await blurDecided();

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
