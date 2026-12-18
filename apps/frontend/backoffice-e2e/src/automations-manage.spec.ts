import { expect, type Page } from '@playwright/test';
import { automationSeed } from './support/board-service/automations';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';

const BOARD_GROUP = 'Quadro Beta';
const NAME = 'Mover ao concluir';

async function openAutomations(page: Page) {
  await page.goto('/');
  await openByMenu({ page, group: BOARD_GROUP, item: 'Automações' });
  await expect(
    page.getByRole('heading', { level: 1, name: 'Automações' }),
  ).toBeVisible();
}

test.describe('automações: gerenciar', () => {
  test('liga e desliga a automação pela linha da lista', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, name: NAME }),
    );
    await openAutomations(page);
    const row = page.getByRole('row', { name: new RegExp(NAME) });

    await expect(row.getByText('Ligada', { exact: true })).toBeVisible();
    await row.getByRole('button', { name: 'Desligar' }).click();
    await expect(
      page.getByText(`Automação "${NAME}" desligada.`),
    ).toBeVisible();
    await expect(row.getByText('Desligada', { exact: true })).toBeVisible();

    await row.getByRole('button', { name: 'Ligar' }).click();
    await expect(page.getByText(`Automação "${NAME}" ligada.`)).toBeVisible();
    await expect(row.getByText('Ligada', { exact: true })).toBeVisible();
    await expect
      .poll(() => board.automationsOf(MAIN_BOARD_ID)[0]?.enabled)
      .toBe(true);
  });

  test('edita o nome pela janela de edição e grava com a versão lida', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, name: NAME }),
    );
    await openAutomations(page);

    await page
      .getByRole('row', { name: new RegExp(NAME) })
      .getByRole('button', { name: 'Editar' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Editar automação' });
    await dialog.getByLabel('Nome').fill('Concluir a tarefa');
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(dialog).toBeHidden();
    await expect(
      page.getByRole('cell', { name: 'Concluir a tarefa', exact: true }),
    ).toBeVisible();
    await expect
      .poll(() => board.automationsOf(MAIN_BOARD_ID)[0]?.name)
      .toBe('Concluir a tarefa');
  });

  test('recusa a edição com condição inválida, mostra o erro no campo e não grava', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, name: NAME }),
    );
    const savedRevision = board.automationsOf(MAIN_BOARD_ID)[0]?.revision;
    board.rejectNextAutomationSave([
      {
        name: 'condition',
        message: 'A expressão não compila: esperado um operador.',
      },
    ]);
    await openAutomations(page);

    await page
      .getByRole('row', { name: new RegExp(NAME) })
      .getByRole('button', { name: 'Editar' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Editar automação' });
    await dialog
      .getByLabel('Condição (opcional)')
      .fill('entrada.cartao.pai !=');
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(
      dialog
        .getByText('A expressão não compila: esperado um operador.')
        .first(),
    ).toBeVisible();
    await expect(dialog).toBeVisible();
    expect(board.automationsOf(MAIN_BOARD_ID)[0]?.revision).toBe(savedRevision);
    expect(board.automationsOf(MAIN_BOARD_ID)[0]?.name).toBe(NAME);
  });

  test('exclui só depois da confirmação, e o cancelamento mantém a automação', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, name: NAME }),
    );
    await openAutomations(page);
    const row = page.getByRole('row', { name: new RegExp(NAME) });

    await row.getByRole('button', { name: 'Excluir' }).click();
    const dialog = page.getByRole('dialog', { name: 'Excluir automação' });
    await dialog.getByRole('button', { name: 'Cancelar' }).click();
    await expect(dialog).toBeHidden();
    await expect(row).toBeVisible();
    expect(board.automationsOf(MAIN_BOARD_ID)).toHaveLength(1);

    await row.getByRole('button', { name: 'Excluir' }).click();
    await page
      .getByRole('dialog', { name: 'Excluir automação' })
      .getByRole('button', { name: 'Excluir automação' })
      .click();

    await expect(page.getByText(`Automação "${NAME}" excluída.`)).toBeVisible();
    await expect(
      page.getByRole('heading', { name: 'Automações' }),
    ).toBeVisible();
    await expect(
      page.getByText('Nenhuma automação neste quadro.'),
    ).toBeVisible();
    expect(board.automationsOf(MAIN_BOARD_ID)).toHaveLength(0);
  });
});
