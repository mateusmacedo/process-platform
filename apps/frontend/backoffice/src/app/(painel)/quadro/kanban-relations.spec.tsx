import { fireEvent, render, screen, within } from '@testing-library/react';
import { boardStorageKey } from '@/shared/board/storage-keys';
import { KanbanBoard } from './kanban-board';
import type { BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { serializeBoard } from './model/storage';
import { RelationsProvider, useRelatedBoards } from './relations-scope';

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      {
        id: 'a',
        title: 'Notebooks',
        relations: [
          {
            boardId: 'board-2',
            boardName: 'Pessoas',
            cardId: 'card-3',
            key: 'PES-3',
            title: 'Admissão da Marina',
          },
        ],
      },
      { id: 'b', title: 'Cadeiras' },
    ],
  },
];

function cardItem(title: string): HTMLElement {
  return screen
    .getByRole('heading', { level: 3, name: title })
    .closest('li') as HTMLElement;
}

function BoardWithRelations() {
  const related = useRelatedBoards();
  return (
    <RelationsProvider
      scope={{
        boardId: 'board-1',
        boardName: 'Compras',
        otherBoards: [{ id: 'board-2', name: 'Pessoas' }],
        related,
      }}
    >
      <KanbanBoard initialLanes={lanes} />
    </RelationsProvider>
  );
}

describe('KanbanBoard: relações com outros quadros', () => {
  afterEach(() => {
    localStorage.clear();
    window.history.replaceState(null, '', '/');
  });

  it('mostra no card quantas relações ele tem e, aberto, a lista com o link', () => {
    render(<BoardWithRelations />);

    expect(
      within(cardItem('Notebooks')).getByText('1 relação com outro quadro', {
        exact: false,
      }),
    ).toBeTruthy();

    fireEvent.click(
      within(cardItem('Notebooks')).getByRole('button', { name: 'Notebooks' }),
    );
    const panel = screen.getByRole('dialog', { name: 'Detalhes do card' });
    const link = within(panel).getByRole('link', { name: /PES-3/ });
    expect(link.getAttribute('href')).toBe('/quadro?quadro=board-2&card=PES-3');
  });

  it('lê os cards do outro quadro gravado no navegador para escolher a relação', async () => {
    const people = createBoard({
      lanes: [
        {
          id: 'todo',
          title: 'A fazer',
          cards: [{ id: 'card-3', title: 'Admissão do Rafael' }],
        },
      ],
    });
    localStorage.setItem(boardStorageKey('board-2'), serializeBoard(people));
    render(<BoardWithRelations />);

    fireEvent.click(
      within(cardItem('Cadeiras')).getByRole('button', { name: 'Cadeiras' }),
    );
    const panel = screen.getByRole('dialog', { name: 'Detalhes do card' });
    fireEvent.change(within(panel).getByLabelText('Outro quadro'), {
      target: { value: 'board-2' },
    });

    const cardSelect = await within(panel).findByLabelText('Card');
    expect(
      within(cardSelect).getByRole('option', { name: /Admissão do Rafael/ }),
    ).toBeTruthy();
  });
});
