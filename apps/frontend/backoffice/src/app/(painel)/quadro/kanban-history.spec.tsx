import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { KanbanBoard } from './kanban-board';
import type { BoardLane } from './model/board';

// Hierarquia: Item A > Item B.
const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A' },
      { id: 'b', title: 'Item B', parentId: 'a' },
    ],
  },
  { id: 'doing', title: 'Em andamento', cards: [{ id: 'c', title: 'Item C' }] },
];

function lane(name: string) {
  return screen.getByRole('region', { name });
}

function cardTitles(laneName: string): string[] {
  return within(lane(laneName))
    .queryAllByRole('heading', { level: 3 })
    .map((heading) => heading.textContent ?? '');
}

function cardItem(title: string): HTMLElement {
  return screen
    .getByRole('heading', { level: 3, name: title })
    .closest('li') as HTMLElement;
}

function openCard(title: string) {
  fireEvent.click(within(cardItem(title)).getByRole('button', { name: title }));
}

function panel() {
  return screen.getByRole('dialog', { name: 'Detalhes do card' });
}

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

function announcement(): string {
  return document.querySelector('[aria-live="assertive"]')?.textContent ?? '';
}

function activity(): string[] {
  return within(within(panel()).getByRole('region', { name: 'Histórico' }))
    .queryAllByRole('listitem')
    .map((item) => item.querySelector('span')?.textContent ?? '');
}

describe('KanbanBoard: arquivo e histórico', () => {
  it('arquiva o card com os filhos e restaura pela lista de arquivados', async () => {
    render(<KanbanBoard initialLanes={lanes} />);
    openCard('Item A');
    fireEvent.click(
      within(panel()).getByRole('button', { name: 'Arquivar card' }),
    );
    await act(() => Promise.resolve());

    expect(cardTitles('A fazer')).toEqual([]);
    expect(announcement()).toBe('Card Item A arquivado.');
    await waitFor(() =>
      expect(document.activeElement).toBe(
        within(lane('A fazer')).getByRole('heading', { level: 2 }),
      ),
    );

    fireEvent.click(button('Arquivados (1)'));
    await act(() => Promise.resolve());
    const list = await screen.findByRole('dialog', {
      name: 'Cards arquivados',
    });
    expect(within(list).getByRole('listitem').textContent).toContain(
      'Item A e 1 card filho',
    );
    fireEvent.click(
      within(list).getByRole('button', { name: 'Restaurar Item A' }),
    );
    await act(() => Promise.resolve());

    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(
      within(cardItem('Item B')).getByText('Filho de Item A'),
    ).toBeTruthy();
    expect(announcement()).toBe('Card Item A restaurado.');
    expect(within(list).getByText('Nenhum card arquivado.')).toBeTruthy();

    fireEvent.click(within(list).getByRole('button', { name: 'Fechar' }));
    await act(() => Promise.resolve());
    await waitFor(() =>
      expect(document.activeElement).toBe(button('Arquivados (0)')),
    );
  });

  it('duplica o card logo abaixo e abre a cópia com o histórico de origem', async () => {
    render(<KanbanBoard initialLanes={lanes} />);
    openCard('Item A');
    fireEvent.click(
      within(panel()).getByRole('button', { name: 'Duplicar card' }),
    );
    await act(() => Promise.resolve());

    expect(cardTitles('A fazer')).toEqual([
      'Item A',
      'Item A (cópia)',
      'Item B',
    ]);
    expect(announcement()).toBe('Card Item A duplicado.');
    await waitFor(() =>
      expect(
        (within(panel()).getByLabelText('Título') as HTMLInputElement).value,
      ).toBe('Item A (cópia)'),
    );
    expect(activity()).toEqual(['Duplicado de QD-1.']);
    expect(within(cardItem('Item A (cópia)')).getByText('QD-4')).toBeTruthy();
  });

  it('mostra o histórico do card, do mais recente para o mais antigo', async () => {
    render(<KanbanBoard initialLanes={lanes} />);
    openCard('Item C');
    expect(within(panel()).getByText('Nenhum registro ainda.')).toBeTruthy();

    fireEvent.change(within(panel()).getByLabelText('Coluna'), {
      target: { value: 'todo' },
    });
    await act(() => Promise.resolve());
    fireEvent.change(within(panel()).getByLabelText('Descrição'), {
      target: { value: 'Texto' },
    });
    await act(() => Promise.resolve());

    expect(activity()).toEqual([
      'Descrição alterada.',
      'Movido de Em andamento para A fazer.',
    ]);
    expect(
      within(panel())
        .getAllByRole('listitem')
        .some((item) => item.querySelector('time')?.textContent),
    ).toBe(true);
  });
});
