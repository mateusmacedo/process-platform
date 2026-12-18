import { expect, type Page } from '@playwright/test';
import { automationSeed } from './support/board-service/automations';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import {
  type BffSessionBody,
  E2E_WORKSPACE,
  test,
} from './support/session-test';
import { openByMenu } from './support/side-menu';

const BOARD_GROUP = 'Quadro Beta';
const NAME = 'Mover ao concluir';

/** Quem lê o quadro mas não altera as automações: `boards:read`, sem `boards:update`. */
const READER: BffSessionBody = {
  user: { displayName: 'Carla Souza', personId: 'person-carla' },
  platformAdmin: false,
  workspaces: [{ ...E2E_WORKSPACE, permissions: ['boards:read'] }],
};

/** Quem edita as automações mas não pode iniciar processo: sem `executions:start`. */
const EDITOR_WITHOUT_START: BffSessionBody = {
  user: { displayName: 'Diego Reis', personId: 'person-diego' },
  platformAdmin: false,
  workspaces: [
    {
      ...E2E_WORKSPACE,
      permissions: ['boards:read', 'boards:update'],
    },
  ],
};

async function openAutomations(page: Page) {
  await page.goto('/');
  await openByMenu({ page, group: BOARD_GROUP, item: 'Automações' });
  await expect(
    page.getByRole('heading', { level: 1, name: 'Automações' }),
  ).toBeVisible();
}

test.describe('automações: permissões', () => {
  test('quem só lê vê a lista e o histórico, sem os botões de edição', async ({
    page,
    board,
    signIn,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, name: NAME }),
    );
    await signIn(READER);
    await openAutomations(page);

    const row = page.getByRole('row', { name: new RegExp(NAME) });
    await expect(
      row.getByRole('cell', { name: NAME, exact: true }),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: `Histórico de ${NAME}` }),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Nova automação' }),
    ).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Editar' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Excluir' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Ligar' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Desligar' })).toHaveCount(0);
  });

  test('sem executions:start, a ação que inicia processo aparece desabilitada na criação', async ({
    page,
    signIn,
  }) => {
    await signIn(EDITOR_WITHOUT_START);
    await openAutomations(page);
    await page.getByRole('button', { name: 'Criar do zero' }).click();

    const dialog = page.getByRole('dialog', { name: 'Nova automação' });
    await expect(
      dialog.getByRole('option', {
        name: 'Iniciar processo (exige executions:start)',
      }),
    ).toBeDisabled();
    await expect(
      dialog.getByRole('option', { name: 'Mover cartão' }),
    ).toBeEnabled();
  });
});
