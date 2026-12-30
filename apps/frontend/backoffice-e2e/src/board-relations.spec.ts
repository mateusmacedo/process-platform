import { expect } from '@playwright/test';
import {
  announcement,
  card,
  cardSection,
  openBoard,
  openCard,
} from './support/board-screen';
import { boardOf } from './support/board-service/baseline';
import { savedCard } from './support/board-setup';
import { test } from './support/session-test';
import { inWorkspace } from './support/workspaces';

const SECTION = 'Relações com outros quadros';

test.describe('quadro kanban: relações com cards de outros quadros', () => {
  test('relaciona o card com o de outro quadro, grava as duas pontas e abre o relacionado pelo link', async ({
    page,
    board,
  }) => {
    board.seedBoard(
      boardOf({
        id: 'board-2',
        name: 'Pessoas',
        lanes: [{ id: 'todo', name: 'A fazer', cards: ['Admissão da Marina'] }],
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
      inWorkspace('/quadro?quadro=board-2&card=QD-1'),
    );
    await expect(card(page, 'Item 4')).toContainText(
      '1 relação com outro quadro',
    );
    await expect
      .poll(() => savedCard({ board, cardId: 'item-4' })?.relatedCardIds)
      .toEqual(['card-1']);
    expect(savedCard({ board, cardId: 'card-1' })?.relatedCardIds).toEqual([
      'item-4',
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
      .poll(() => savedCard({ board, cardId: 'item-4' })?.relatedCardIds)
      .toEqual([]);
    expect(savedCard({ board, cardId: 'card-1' })?.relatedCardIds).toEqual([]);
  });
});
