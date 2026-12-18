import { expect } from '@playwright/test';
import { automationSeed } from './support/board-service/automations';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';

test.describe('automações do quadro', () => {
  test('abre pelo menu e lista a automação do quadro', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, name: 'Mover ao concluir' }),
    );

    await page.goto('/');
    await openByMenu({ page, group: 'Quadro Beta', item: 'Automações' });

    await expect(
      page.getByRole('heading', { level: 1, name: 'Automações' }),
    ).toBeVisible();
    await expect(
      page.getByRole('cell', { name: 'Mover ao concluir', exact: true }),
    ).toBeVisible();
  });
});
