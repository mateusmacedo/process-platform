import { expect } from '@playwright/test';
import { boardOf } from './support/board-documents';
import {
  announcement,
  card,
  cardSection,
  openBoard,
  openCard,
} from './support/board-screen';
import { savedCard } from './support/board-setup';
import { test } from './support/mock-test';

const SECTION = 'Relações com outros quadros';

test.describe('quadro kanban: relações com cards de outros quadros', () => {
  test('relaciona o card com o de outro quadro, grava as duas pontas e abre o relacionado pelo link', async ({
    page,
    mock,
  }) => {
    await mock.seedBoard(
      boardOf({
        id: 'board-2',
        name: 'Pessoas',
        lanes: [
          { id: 'todo', title: 'A fazer', cards: ['Admissão da Marina'] },
        ],
      }),
    );
    await openBoard(page);
    const relations = cardSection(await openCard(page, 'Item 4'), SECTION);
    await expect(relations).toContainText(
      'Nenhuma relação com cards de outros quadros.',
    );

    await relations
      .getByLabel('Outro quadro')
      .selectOption({ label: 'Pessoas' });
    await relations
      .getByLabel('Card')
      .selectOption({ label: 'QD-1 Admissão da Marina (A fazer)' });
    await relations.getByRole('button', { name: 'Relacionar' }).click();

    await expect(announcement(page)).toHaveText(
      'Item 4 passou a se relacionar com QD-1 Admissão da Marina (Pessoas).',
    );
    const link = relations.getByRole('link', { name: /Admissão da Marina/ });
    await expect(link).toHaveAttribute(
      'href',
      '/quadro?quadro=board-2&card=QD-1',
    );
    await expect(card(page, 'Item 4')).toContainText(
      '1 relação com outro quadro',
    );
    await expect
      .poll(
        async () => (await savedCard({ mock, cardId: 'item-4' }))?.relations,
      )
      .toEqual([
        {
          boardId: 'board-2',
          boardName: 'Pessoas',
          cardId: 'card-1',
          key: 'QD-1',
          title: 'Admissão da Marina',
        },
      ]);
    const other = await savedCard({
      mock,
      cardId: 'card-1',
      boardId: 'board-2',
    });
    expect(other?.relations).toEqual([
      {
        boardId: 'board-1',
        boardName: 'Quadro principal',
        cardId: 'item-4',
        key: 'QD-4',
        title: 'Item 4',
      },
    ]);

    await link.click();
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await expect(details.getByLabel('Título')).toHaveValue(
      'Admissão da Marina',
    );
    const back = cardSection(details, SECTION);
    await expect(back.getByRole('link', { name: /Item 4/ })).toBeVisible();

    await back
      .getByRole('button', { name: 'Desfazer a relação com QD-4 Item 4' })
      .click();
    await expect(back).toContainText(
      'Nenhuma relação com cards de outros quadros.',
    );
    await expect
      .poll(
        async () => (await savedCard({ mock, cardId: 'item-4' }))?.relations,
      )
      .toBeUndefined();
  });
});
