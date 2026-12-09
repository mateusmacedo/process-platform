import { expect, type Locator, type Page } from '@playwright/test';

import {
  card,
  cardTitles,
  lane,
  openBoard,
  openCard,
} from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { test } from './support/session-test';

const INITIAL_TODO = ['Item 1', 'Item 2', 'Item 3'];

function waiting(page: Page, label: string): Locator {
  return page.getByRole('status').filter({ hasText: label });
}

function notice(page: Page, text: string): Locator {
  return page.getByRole('alert').filter({ hasText: text });
}

interface ElsewhereEdit {
  readonly board: BoardWorld;
  readonly title: string;
}

/**
 * A edição de outra pessoa, feita direto no serviço com a tela aberta: o card passa a uma revisão que a página não
 * leu, e a próxima edição dela leva a revisão antiga em `If-Match`.
 */
function retitleElsewhere({ board, title }: ElsewhereEdit): void {
  const original = board.cardByTitle('Item 4');
  if (original === undefined) {
    throw new Error('A base do e2e não tem o Item 4.');
  }
  board.saveCard({ ...original, title, revision: original.revision + 1 });
}

test.describe('quadro kanban: leitura pela API', () => {
  test('mostra a espera enquanto os quadros e o quadro aberto não chegam', async ({
    page,
    mockScenario,
  }) => {
    await mockScenario.start('slow');
    await page.goto('/quadro');

    await expect(waiting(page, 'Carregando os quadros…')).toBeVisible();
    await expect(waiting(page, 'Carregando o quadro…')).toBeVisible();

    await expect(cardTitles(page, 'A fazer')).toHaveText(INITIAL_TODO);
    await expect(waiting(page, 'Carregando')).toHaveCount(0);
  });

  test('avisa a falha da leitura e abre o quadro com Tentar de novo', async ({
    page,
    mockScenario,
  }) => {
    await mockScenario.start('error');
    await page.goto('/quadro');
    const failure = notice(page, 'Não foi possível carregar os quadros.');
    await expect(failure).toContainText(
      'O servidor encontrou um problema. Tente de novo em instantes.',
    );

    await mockScenario.stop();
    await failure.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(cardTitles(page, 'A fazer')).toHaveText(INITIAL_TODO);
    await expect(failure).toHaveCount(0);
  });
});

test.describe('quadro kanban: gravação pela API', () => {
  test('avisa a falha da gravação, mantém a mudança na tela e grava com Tentar de novo', async ({
    page,
    board,
    mockScenario,
  }) => {
    await openBoard(page);
    await mockScenario.start('unavailable');
    await card(page, 'Item 1').dragTo(lane(page, 'Concluído'));

    const failure = notice(
      page,
      'As últimas mudanças ainda não foram gravadas no servidor',
    );
    await expect(failure).toBeVisible();
    await expect(cardTitles(page, 'Concluído')).toHaveText(['Item 1']);
    expect(board.cardTitles({ columnName: 'Concluído' })).toEqual([]);

    await mockScenario.stop();
    await failure.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(failure).toHaveCount(0);
    await expect
      .poll(() => board.cardTitles({ columnName: 'Concluído' }))
      .toEqual(['Item 1']);
  });
});

test.describe('quadro kanban: edição sobre uma revisão velha', () => {
  test('recusa a edição com 412, mostra a versão do servidor e pede a mudança de novo', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    const details = await openCard(page, 'Item 4');
    retitleElsewhere({ board, title: 'Item 4 de outra pessoa' });

    await details.getByLabel('Descrição').fill('Minha descrição');

    await expect(
      page.getByText(
        'Este item mudou em outro lugar depois que você o abriu. A tela já mostra a versão atual; faça a mudança de novo.',
      ),
    ).toBeVisible();
    await expect(card(page, 'Item 4 de outra pessoa')).toBeVisible();
    expect(board.cardByTitle('Item 4 de outra pessoa')?.description).toBe('');
  });
});
