import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  announcement,
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import { cardTitles, lane } from './lane-screen-test-kit';
import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { readingsDone } from './service-screen-test-kit';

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

/** A hierarquia Item A > Item B, e o Item C solto em outra coluna. */
function historyBoard(): Board {
  return createBoard({ lanes });
}

async function openDetailsOf(title: string): Promise<void> {
  openCard(title);
  await screen.findByRole('dialog', { name: 'Detalhes do card' });
  await readingsDone();
}

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

function activity(): string[] {
  return within(
    within(detailsPanel()).getByRole('region', { name: 'Histórico' }),
  )
    .queryAllByRole('listitem')
    .map((item) => item.querySelector('span')?.textContent ?? '');
}

describe('ServiceKanbanBoard: arquivo, cópia e histórico', () => {
  afterEach(() => localStorage.clear());

  it('arquiva o card com os filhos e restaura pela lista de arquivados', async () => {
    await renderBoard({ board: historyBoard() });
    await openDetailsOf('Item A');
    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Arquivar card' }),
    );

    await waitFor(() => expect(announcement()).toBe('Card Item A arquivado.'));
    expect(cardTitles('A fazer')).toEqual([]);
    await waitFor(() =>
      expect(document.activeElement).toBe(
        within(lane('A fazer')).getByRole('heading', { level: 2 }),
      ),
    );

    fireEvent.click(button('Arquivados (1)'));
    const list = await screen.findByRole('dialog', {
      name: 'Cards arquivados',
    });
    expect(within(list).getByRole('listitem').textContent).toContain('Item A');
    fireEvent.click(
      within(list).getByRole('button', { name: 'Restaurar Item A' }),
    );

    await waitFor(() => expect(announcement()).toBe('Card Item A restaurado.'));
    expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
    expect(
      within(cardItem('Item B')).getByText('Filho de Item A'),
    ).toBeTruthy();
    expect(within(list).getByText('Nenhum card arquivado.')).toBeTruthy();

    fireEvent.click(within(list).getByRole('button', { name: 'Fechar' }));
    await waitFor(() =>
      expect(document.activeElement).toBe(button('Arquivados (0)')),
    );
  });

  it('duplica o card logo abaixo e abre a cópia com o próximo código', async () => {
    await renderBoard({
      board: createBoard({
        lanes: [
          {
            id: 'todo',
            title: 'A fazer',
            cards: [
              { id: 'a', title: 'Item A' },
              { id: 'b', title: 'Item B' },
            ],
          },
        ],
      }),
    });
    await openDetailsOf('Item A');
    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Duplicar card' }),
    );

    await waitFor(() => expect(announcement()).toBe('Card Item A duplicado.'));
    expect(cardTitles('A fazer')).toEqual([
      'Item A',
      'Item A (cópia)',
      'Item B',
    ]);
    await waitFor(() =>
      expect(
        (within(detailsPanel()).getByLabelText('Título') as HTMLInputElement)
          .value,
      ).toBe('Item A (cópia)'),
    );
    expect(within(cardItem('Item A (cópia)')).getByText('QD-3')).toBeTruthy();
  });

  it('relê o histórico do card depois da mudança, do mais recente para o mais antigo', async () => {
    const service = await renderBoard({ board: historyBoard() });
    await openDetailsOf('Item C');
    expect(
      within(detailsPanel()).getByText('Nenhum registro ainda.'),
    ).toBeTruthy();

    service.seedActivity({
      cardId: 'c',
      entries: [
        { type: 'card.description-changed.v1' },
        {
          type: 'card.moved.v1',
          body: { fromColumnId: 'doing', toColumnId: 'todo' },
        },
      ],
    });
    fireEvent.change(within(detailsPanel()).getByLabelText('Coluna'), {
      target: { value: 'todo' },
    });
    await waitFor(() => expect(cardTitles('A fazer')).toContain('Item C'));
    fireEvent.change(within(detailsPanel()).getByLabelText('Descrição'), {
      target: { value: 'Texto' },
    });

    await waitFor(() =>
      expect(activity()).toEqual([
        'Descrição alterada.',
        'Movido de Em andamento para A fazer.',
      ]),
    );
    expect(
      within(detailsPanel())
        .getAllByRole('listitem')
        .some((item) => item.querySelector('time')?.textContent),
    ).toBe(true);
  });
});
