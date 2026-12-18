import { expect, type Page } from '@playwright/test';
import { automationSeed } from './support/board-service/automations';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';

const BOARD_GROUP = 'Quadro Beta';
const NAME = 'Mover ao concluir';

async function openTestDialog(page: Page) {
  await page.goto('/');
  await openByMenu({ page, group: BOARD_GROUP, item: 'Automações' });
  await page
    .getByRole('row', { name: new RegExp(NAME) })
    .getByRole('button', { name: 'Testar' })
    .click();
  return page.getByRole('dialog', { name: `Testar "${NAME}"` });
}

test.describe('automações: teste a seco', () => {
  test('mostra o que rodaria com os campos opcionais do cartão e do evento, sem gravar nada', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, name: NAME }),
    );
    const cardsBefore = board.cardTitles({ columnName: 'A fazer' });
    const dialog = await openTestDialog(page);

    await dialog.getByLabel('Título do cartão').fill('Pagar fornecedor');
    await dialog.getByLabel('Irmãos, com o próprio cartão').fill('3');
    await dialog.getByLabel('Irmãos concluídos').fill('2');
    await dialog.getByLabel('Causa do encerramento').fill('completed');
    await dialog
      .getByRole('checkbox', { name: 'O cartão de exemplo tem cartão pai' })
      .check();

    const sent = page.waitForRequest(
      (request) =>
        request.url().includes('/test-runs') &&
        request.method() === 'POST' &&
        (request.postData() ?? '').includes('siblingsTotal'),
    );
    await dialog.getByRole('button', { name: 'Testar a seco' }).click();
    const body = (await sent).postData() ?? '';

    expect(body).toContain('"title":"Pagar fornecedor"');
    expect(body).toContain('"siblingsDone"');
    expect(body).toContain('"cause":"completed"');
    await expect(
      dialog.getByText('A automação rodaria com este evento.'),
    ).toBeVisible();
    await expect(dialog.getByText('Nada foi gravado no quadro.')).toBeVisible();
    await expect(dialog.getByText('Mover cartão')).toBeVisible();

    expect(board.automationsOf(MAIN_BOARD_ID)).toHaveLength(1);
    expect(board.cardTitles({ columnName: 'A fazer' })).toEqual(cardsBefore);
  });
});
