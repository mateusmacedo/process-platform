import { expect, type Page } from '@playwright/test';
import { AUTOMATION_TEMPLATES } from './support/board-service/automations';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';

const BOARD_GROUP = 'Quadro Beta';

async function openAutomations(page: Page) {
  await page.goto('/');
  await openByMenu({ page, group: BOARD_GROUP, item: 'Automações' });
  await expect(
    page.getByRole('heading', { level: 1, name: 'Automações' }),
  ).toBeVisible();
}

/** Com a lista vazia, a tela oferece "Criar do zero" no lugar do botão "Nova automação". */
async function openNewAutomation(page: Page, trigger = 'Nova automação') {
  await page.getByRole('button', { name: trigger, exact: true }).click();
  return page.getByRole('dialog', { name: 'Nova automação' });
}

test.describe('automações: criar', () => {
  test('cria uma automação a partir de cada um dos quatro modelos', async ({
    page,
    board,
  }) => {
    board.saveAutomation({
      id: 'aut-existente',
      boardId: MAIN_BOARD_ID,
      name: 'Já existe',
      enabled: true,
      trigger: { kind: 'event', type: 'card.created', version: 1 },
      actions: [],
      revision: 1,
      createdAt: '2026-12-17T12:00:00.000Z',
      createdBy: 'pessoa-seed',
      updatedAt: '2026-12-17T12:00:00.000Z',
      updatedBy: 'pessoa-seed',
    });
    await openAutomations(page);

    for (const template of AUTOMATION_TEMPLATES) {
      const name = String(template.name);
      const dialog = await openNewAutomation(page);
      await dialog
        .getByLabel('Começar de um modelo')
        .selectOption({ label: name });
      await expect(dialog.getByLabel('Nome')).toHaveValue(name);
      await dialog.getByRole('button', { name: 'Criar automação' }).click();
      await expect(dialog).toBeHidden();
      await expect(page.getByRole('cell', { name, exact: true })).toBeVisible();
    }

    await expect(page.getByRole('row')).toHaveCount(
      AUTOMATION_TEMPLATES.length + 2,
    );
  });

  test('cria uma automação do zero com gatilho, condição CEL e ação', async ({
    page,
    board,
  }) => {
    await openAutomations(page);
    const dialog = await openNewAutomation(page, 'Criar do zero');

    await dialog.getByLabel('Nome').fill('Concluir ao fim do processo');
    await dialog
      .getByLabel('Quando')
      .selectOption({ label: 'Processo encerrado' });
    await dialog
      .getByLabel('Condição (opcional)')
      .fill('entrada.evento.causa == "completed"');
    await dialog
      .getByLabel('Adicionar ação')
      .selectOption({ label: 'Mover cartão' });
    await dialog
      .getByLabel('Destino')
      .first()
      .selectOption({ label: 'Coluna de conclusão' });
    await dialog.getByRole('button', { name: 'Criar automação' }).click();

    await expect(dialog).toBeHidden();
    await expect(
      page.getByRole('cell', {
        name: 'Concluir ao fim do processo',
        exact: true,
      }),
    ).toBeVisible();
    await expect(
      page.getByRole('cell', { name: 'Processo encerrado', exact: true }),
    ).toBeVisible();
    await expect
      .poll(() => board.automationsOf(MAIN_BOARD_ID).map((item) => item.name))
      .toContain('Concluir ao fim do processo');
  });

  test('mostra o motivo por campo quando o board recusa a condição com 422', async ({
    page,
    board,
  }) => {
    board.rejectNextAutomationSave([
      {
        name: 'condition',
        message: 'A expressão não compila: esperado um operador.',
      },
    ]);
    await openAutomations(page);
    const dialog = await openNewAutomation(page, 'Criar do zero');

    await dialog.getByLabel('Nome').fill('Condição quebrada');
    await dialog
      .getByLabel('Condição (opcional)')
      .fill('entrada.cartao.pai !=');
    await dialog.getByRole('button', { name: 'Criar automação' }).click();

    await expect(
      dialog
        .getByText('A expressão não compila: esperado um operador.')
        .first(),
    ).toBeVisible();
    await expect(dialog).toBeVisible();
    await expect(
      page.getByRole('cell', { name: 'Condição quebrada', exact: true }),
    ).toHaveCount(0);
    expect(board.automationsOf(MAIN_BOARD_ID)).toHaveLength(0);
  });
});
