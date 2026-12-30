import { fireEvent, screen, within } from '@testing-library/react';

import {
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import type { Board } from './model/board';
import { createBoard } from './model/board-state';
import { readingsDone } from './service-screen-test-kit';
import type { BoardSeed } from './store/board-service-test-kit';

const PEOPLE: BoardSeed = {
  id: 'board-2',
  name: 'Pessoas',
  codePrefix: 'PES',
  columns: [
    {
      id: 'c-9',
      name: 'A fazer',
      cards: [
        {
          id: 'card-3',
          title: 'Admissão da Marina',
          number: 3,
          relatedCardIds: ['a'],
        },
        { id: 'card-4', title: 'Admissão do Rafael', number: 4 },
      ],
    },
  ],
};

/** O quadro de compras, com Notebooks já relacionado à Admissão da Marina, do quadro de pessoas. */
function purchasesBoard(): Board {
  return createBoard({
    lanes: [
      {
        id: 'todo',
        title: 'A fazer',
        cards: [
          { id: 'a', title: 'Notebooks', relatedCardIds: ['card-3'] },
          { id: 'b', title: 'Cadeiras' },
        ],
      },
    ],
  });
}

async function openDetailsOf(title: string): Promise<void> {
  openCard(title);
  await screen.findByRole('dialog', { name: 'Detalhes do card' });
  await readingsDone();
}

describe('ServiceKanbanBoard: relações com outros quadros', () => {
  afterEach(() => {
    localStorage.clear();
    window.history.replaceState(null, '', '/');
  });

  it('mostra no card quantas relações ele tem e, aberto, a lista com o link', async () => {
    await renderBoard({ board: purchasesBoard(), otherBoards: [PEOPLE] });

    expect(
      within(cardItem('Notebooks')).getByText('1 relação com outro quadro', {
        exact: false,
      }),
    ).toBeTruthy();

    await openDetailsOf('Notebooks');
    const link = await within(detailsPanel()).findByRole('link', {
      name: /PES-3/,
    });
    expect(link.getAttribute('href')).toBe(
      '/quadro?quadro=board-2&card=PES-3&espaco=w-1',
    );
  });

  it('lê os cards do outro quadro no serviço para escolher a relação', async () => {
    await renderBoard({ board: purchasesBoard(), otherBoards: [PEOPLE] });

    await openDetailsOf('Cadeiras');
    fireEvent.change(within(detailsPanel()).getByLabelText('Outro quadro'), {
      target: { value: 'board-2' },
    });

    const cardSelect = await within(detailsPanel()).findByLabelText('Card');
    expect(
      within(cardSelect).getByRole('option', { name: /Admissão do Rafael/ }),
    ).toBeTruthy();
  });
});
