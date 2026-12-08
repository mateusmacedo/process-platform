import {
  cleanup,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import {
  announcement,
  cardItem,
  renderBoard,
  showView,
} from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { boardStorageKey } from './model/workspace';
import { readingsDone } from './service-screen-test-kit';
import { SCREEN_BOARD_ID } from './store/board-seed-test-data';
import { boardViewKey } from './use-board-view';

const VIEW_KEY = boardViewKey(boardStorageKey(SCREEN_BOARD_ID));

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'p', title: 'Pai' },
      { id: 'a', title: 'Filho A', parentId: 'p', dueDate: '2026-03-01' },
      { id: 's', title: 'Solto' },
    ],
  },
  {
    id: 'doing',
    title: 'Em andamento',
    cards: [{ id: 'b', title: 'Filho B', parentId: 'p' }],
  },
  { id: 'done', title: 'Concluído', cards: [] },
];

function viewsBoard(): Board {
  return createBoard({ lanes });
}

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

/** Código, título e coluna de cada linha da tabela, na ordem da tela. */
function bodyRows(): string[][] {
  const table = screen.getByRole('table');
  return within(table)
    .getAllByRole('row')
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole('cell')
        .slice(0, 3)
        .map((cell) => cell.textContent ?? ''),
    );
}

function swimlanesSwitch(): HTMLInputElement {
  return screen.getByRole('checkbox', {
    name: 'Linhas por card pai',
  }) as HTMLInputElement;
}

/** A célula destaca a faixa sob o card arrastado; o destaque não tem papel nem rótulo para o leitor de tela. */
function isDropTarget(element: HTMLElement): boolean {
  return element.className.includes('kanban-lane--drop-target');
}

describe('ServiceKanbanBoard: visão em lista', () => {
  afterEach(() => {
    localStorage.clear();
    window.history.replaceState(null, '', '/');
  });

  it('mostra um card por linha, ordena pelo cabeçalho e abre o card', async () => {
    await renderBoard({ board: viewsBoard() });

    showView('Lista');

    expect(screen.queryByRole('region', { name: 'A fazer' })).toBeNull();
    expect(bodyRows()).toEqual([
      ['QD-1', 'Pai', 'A fazer'],
      ['QD-2', 'Filho A', 'A fazer'],
      ['QD-3', 'Solto', 'A fazer'],
      ['QD-4', 'Filho B', 'Em andamento'],
    ]);
    expect(button('Lista').getAttribute('aria-pressed')).toBe('true');
    expect(swimlanesSwitch()).toHaveProperty('disabled', true);

    fireEvent.click(button('Título'));
    expect(bodyRows().map((row) => row[1])).toEqual([
      'Filho A',
      'Filho B',
      'Pai',
      'Solto',
    ]);
    expect(
      screen
        .getByRole('columnheader', { name: /Título/ })
        .getAttribute('aria-sort'),
    ).toBe('ascending');
    fireEvent.click(button('Título'));
    expect(bodyRows()[0]?.[1]).toBe('Solto');

    fireEvent.click(
      within(screen.getByRole('table')).getByRole('button', {
        name: 'Filho B',
      }),
    );
    expect(
      await screen.findByRole('dialog', { name: 'Detalhes do card' }),
    ).toBeTruthy();
    await readingsDone();
  });

  it('mostra só os cards da busca e grava a visão escolhida', async () => {
    await renderBoard({ board: viewsBoard() });
    showView('Lista');
    fireEvent.change(screen.getByRole('searchbox'), {
      target: { value: 'filho' },
    });
    expect(bodyRows().map((row) => row[1])).toEqual(['Filho A', 'Filho B']);
    fireEvent.change(screen.getByRole('searchbox'), {
      target: { value: 'nada disso' },
    });
    expect(screen.getByText('Nenhum card para mostrar.')).toBeTruthy();
    expect(localStorage.getItem(VIEW_KEY)).toContain('list');

    cleanup();
    await renderBoard({ board: viewsBoard() });
    expect(screen.getByRole('table')).toBeTruthy();
    showView('Quadro');
    expect(screen.getByRole('region', { name: 'A fazer' })).toBeTruthy();
  });
});

describe('ServiceKanbanBoard: linhas por card pai', () => {
  afterEach(() => {
    localStorage.clear();
    window.history.replaceState(null, '', '/');
  });

  it('agrupa os filhos na linha do pai e os sem pai no fim', async () => {
    await renderBoard({ board: viewsBoard() });

    fireEvent.click(swimlanesSwitch());

    const parentRow = screen.getByRole('region', { name: 'QD-1 Pai' });
    expect(
      within(
        within(parentRow).getByRole('group', { name: 'A fazer em Pai' }),
      ).getByText('Filho A'),
    ).toBeTruthy();
    expect(
      within(
        within(parentRow).getByRole('group', { name: 'Em andamento em Pai' }),
      ).getByText('Filho B'),
    ).toBeTruthy();
    const orphans = screen.getByRole('region', { name: 'Sem card pai' });
    expect(within(orphans).getByText('Solto')).toBeTruthy();
    expect(screen.queryByRole('region', { name: 'Arquivados' })).toBeNull();
  });

  it('leva o card solto na célula para o fim daquela coluna', async () => {
    await renderBoard({ board: viewsBoard() });
    fireEvent.click(swimlanesSwitch());
    const parentRow = screen.getByRole('region', { name: 'QD-1 Pai' });
    const target = within(parentRow).getByRole('group', {
      name: 'Concluído em Pai',
    });

    fireDrag({ kind: 'dragStart', element: cardItem('Filho A') });
    expect(fireDrag({ kind: 'dragOver', element: target })).toBe(false);
    expect(isDropTarget(target)).toBe(true);
    fireDrag({ kind: 'dragLeave', element: target, relatedTarget: null });
    expect(isDropTarget(target)).toBe(false);
    fireDrag({ kind: 'dragOver', element: target });
    fireDrag({ kind: 'drop', element: target });

    await waitFor(() =>
      expect(announcement()).toBe('Card Filho A movido para Concluído.'),
    );
    const cell = within(
      screen.getByRole('region', { name: 'QD-1 Pai' }),
    ).getByRole('group', { name: 'Concluído em Pai' });
    expect(within(cell).getByText('Filho A')).toBeTruthy();
    expect(fireDrag({ kind: 'dragOver', element: cell })).toBe(true);
    fireDrag({ kind: 'drop', element: cell });
  });

  it('não solta na célula de coluna bloqueada nem na mesma coluna', async () => {
    await renderBoard({ board: viewsBoard() });
    fireEvent.click(button('Ações da coluna Concluído'));
    fireEvent.click(
      within(screen.getByRole('region', { name: 'Concluído' })).getByRole(
        'button',
        { name: 'Bloquear coluna' },
      ),
    );
    await waitFor(() =>
      expect(announcement()).toBe('Coluna Concluído bloqueada.'),
    );
    fireEvent.click(swimlanesSwitch());
    const parentRow = screen.getByRole('region', { name: 'QD-1 Pai' });

    fireDrag({ kind: 'dragStart', element: cardItem('Filho A') });
    expect(
      fireDrag({
        kind: 'dragOver',
        element: within(parentRow).getByRole('group', {
          name: 'Concluído em Pai',
        }),
      }),
    ).toBe(true);
    const same = within(parentRow).getByRole('group', {
      name: 'A fazer em Pai',
    });
    fireDrag({ kind: 'dragOver', element: same });
    fireDrag({ kind: 'drop', element: same });
    expect(within(same).getByText('Filho A')).toBeTruthy();
  });
});
