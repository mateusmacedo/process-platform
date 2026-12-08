import { expect, type Page } from '@playwright/test';

import {
  addCard,
  card,
  cardTitles,
  lane,
  openBoard,
} from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { test } from './support/session-test';

const NEW_BOARD_NAME = 'Operações de TI';

/** WHY: o arraste precisa do card e da coluna de arquivados, a última, na tela ao mesmo tempo. */
const ARCHIVE_DRAG_VIEWPORT = { width: 1680, height: 900 };

/** Os cards da coluna "A fazer" do quadro criado pela tela, como o serviço guardou. */
function newBoardTodo(board: BoardWorld): readonly string[] {
  const created = board.boards.find((item) => item.name === NEW_BOARD_NAME);
  if (created === undefined) {
    return [];
  }
  return board.cardTitles({ columnName: 'A fazer', boardId: created.id });
}

interface NewBoardReload {
  readonly page: Page;
  readonly board: BoardWorld;
  /** Os cards que a coluna "A fazer" do quadro novo precisa ter no serviço antes de recarregar. */
  readonly todo: readonly string[];
}

/**
 * WHY: o quadro novo e o card dele são gravados no servidor um instante depois; recarregar antes disso abriria o
 * quadro principal, o único que o servidor conhece.
 */
async function reloadOnceSaved({
  page,
  board,
  todo,
}: NewBoardReload): Promise<void> {
  await expect.poll(() => newBoardTodo(board)).toEqual(todo);
  await page.reload();
}

test.describe('quadro kanban: limite, bloqueio e ocultação das colunas', () => {
  test('a coluna cheia com bloqueio recusa o card arrastado com o 409 do serviço', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    const doing = lane(page, 'Em andamento');
    await page
      .getByRole('button', { name: 'Ações da coluna Em andamento' })
      .click();
    await doing.getByRole('button', { name: 'Limite de cards' }).click();
    await page.getByLabel('Máximo de cards').fill('1');
    await page
      .getByRole('checkbox', {
        name: 'Bloquear a entrada de cards com a coluna cheia',
      })
      .check();
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(doing.getByText(/^Coluna cheia: 1 de 1 cards/)).toBeVisible();

    await card(page, 'Item 1').dragTo(doing);
    await expect(page.getByText(/Em andamento está com 1 de 1/)).toBeVisible();
    await expect(cardTitles(page, 'Em andamento')).toHaveText(['Item 4']);
    await expect(cardTitles(page, 'A fazer')).toContainText(['Item 1']);
    expect(board.cardTitles({ columnName: 'Em andamento' })).toEqual([
      'Item 4',
    ]);
  });

  test('oculta, bloqueia e arquiva pela coluna de arquivados', async ({
    page,
  }) => {
    await page.setViewportSize(ARCHIVE_DRAG_VIEWPORT);
    await openBoard(page);
    const doing = lane(page, 'Em andamento');
    await page
      .getByRole('button', { name: 'Ações da coluna Em andamento' })
      .click();
    await doing.getByRole('button', { name: 'Bloquear coluna' }).click();
    await expect(doing.getByText(/^Coluna bloqueada: libere/)).toBeVisible();
    await expect(
      doing.getByRole('button', { name: 'Adicionar card' }),
    ).toHaveCount(0);

    const archive = lane(page, 'Arquivados');
    await card(page, 'Item 1').dragTo(
      archive.getByRole('heading', { name: 'Arquivados' }),
    );
    await expect(archive.getByText('Item 1')).toBeVisible();
    await archive
      .getByRole('button', { name: 'Ver Item 1, arquivado' })
      .click();
    const view = page.getByRole('dialog', { name: /^Card arquivado QD-1/ });
    await expect(view.getByText('Só leitura', { exact: false })).toBeVisible();
    await view.getByRole('button', { name: 'Fechar' }).click();

    await page
      .getByRole('button', { name: 'Ações da coluna Concluído' })
      .click();
    await lane(page, 'Concluído')
      .getByRole('button', { name: 'Ocultar coluna' })
      .click();
    await expect(lane(page, 'Concluído')).toHaveCount(0);
    await page.getByRole('button', { name: 'Colunas ocultas (1)' }).click();
    await page.getByRole('button', { name: 'Mostrar Concluído' }).click();
    await expect(lane(page, 'Concluído')).toBeVisible();
  });
});

test.describe('quadro kanban: outro quadro e lista', () => {
  test('cria outro quadro com prefixo próprio e volta ao principal', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    await page.getByRole('button', { name: 'Novo quadro' }).click();
    const dialog = page.getByRole('dialog', { name: 'Novo quadro' });
    await dialog.getByLabel('Nome do quadro').fill(NEW_BOARD_NAME);
    await expect(dialog.getByLabel('Prefixo do código dos cards')).toHaveValue(
      'ODT',
    );
    await dialog.getByRole('button', { name: 'Criar' }).click();

    await expect(page).not.toHaveURL(/quadro=board-1/);
    await expect(page).toHaveURL(/quadro=/);
    await page.getByRole('button', { name: 'Adicionar coluna' }).click();
    const columnName = page.getByRole('textbox', {
      name: 'Nome da nova coluna',
    });
    await columnName.fill('A fazer');
    await columnName.press('Enter');
    await addCard({ page, laneName: 'A fazer', title: 'Trocar servidor' });
    await expect(lane(page, 'A fazer').getByText('ODT-1')).toBeVisible();

    await reloadOnceSaved({ page, board, todo: ['Trocar servidor'] });
    await expect(
      page.getByLabel('Quadro', { exact: true }).locator('option:checked'),
    ).toHaveText(NEW_BOARD_NAME);
    await expect(cardTitles(page, 'A fazer')).toHaveText(['Trocar servidor']);

    await page.getByLabel('Quadro', { exact: true }).selectOption({
      label: 'Quadro principal',
    });
    await expect(page).toHaveURL(/quadro=board-1/);
    await expect(cardTitles(page, 'A fazer').first()).toHaveText('Item 1');
  });

  test('mostra a lista ordenável e as linhas por card pai', async ({
    page,
  }) => {
    await openBoard(page);
    await page.getByRole('button', { name: 'Lista' }).click();
    const table = page.getByRole('table');
    await expect(table.getByRole('row')).toHaveCount(5);
    await table.getByRole('button', { name: 'Coluna' }).click();
    await table.getByRole('button', { name: 'Coluna' }).click();
    await expect(table.getByRole('row').nth(1)).toContainText('Em andamento');

    await page.getByRole('button', { name: 'Quadro', exact: true }).click();
    await page.getByLabel('Linhas por card pai').check();
    const parentRow = page.getByRole('region', { name: 'QD-1 Item 1' });
    await expect(
      parentRow.getByRole('group', { name: 'A fazer em Item 1' }),
    ).toContainText('Item 2');
    await expect(
      page.getByRole('region', { name: 'Sem card pai' }),
    ).toContainText('Item 4');
  });
});
