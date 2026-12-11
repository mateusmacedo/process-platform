import { expect, type Locator, type Page } from '@playwright/test';

import { boardOf } from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import { decisionDialog } from './support/card-process-screen';
import {
  EXAMPLE_PROCESS,
  MAIN_PROCESS_ID,
  PURCHASE_PROCESS,
  purchaseProcess,
} from './support/process-documents';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';

const PURCHASE_ID = 'process-purchase';
const OTHER_BOARD = 'Pessoas';
const OTHER_CARD = 'Admissão da Marina';
const TASK_COLUMNS = [
  'Etapa',
  'Tipo',
  'Processo',
  'Cartão',
  'Quadro',
  'Esperando desde',
  'Ações',
];

function tasksTable(page: Page): Locator {
  return page.getByRole('table', { name: 'Tarefas esperando decisão' });
}

function taskRow(page: Page, stepName: string): Locator {
  return tasksTable(page).getByRole('row').filter({ hasText: stepName });
}

test.describe('processos: tela "Tarefas"', () => {
  test.beforeEach(({ board, processes, runs }) => {
    processes.seed(purchaseProcess());
    board.seedBoard(
      boardOf({
        id: 'board-2',
        name: OTHER_BOARD,
        lanes: [{ id: 'todo', name: 'A fazer', cards: [OTHER_CARD] }],
      }),
    );
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
    seedBinding({
      board,
      binding: {
        boardId: 'board-2',
        triggerColumnId: 'todo',
        processId: MAIN_PROCESS_ID,
      },
    });
    runs.startOnCard({ cardId: 'item-4', bindingKey: PURCHASE_ID });
    runs.startOnCard({ cardId: 'card-1', bindingKey: MAIN_PROCESS_ID });
  });

  test('lista as etapas que esperam decisão, filtra pelo quadro, decide e leva ao card', async ({
    page,
    runs,
  }) => {
    await page.goto('/');
    await openByMenu({ page, group: 'Processos', item: 'Tarefas' });

    await expect(
      page.getByRole('heading', { level: 1, name: 'Tarefas' }),
    ).toBeVisible();
    await expect(tasksTable(page).getByRole('columnheader')).toHaveText(
      TASK_COLUMNS,
    );
    const request = taskRow(page, 'Preencher o pedido');
    await expect(request).toContainText('Tarefa humana');
    await expect(request).toContainText(`${PURCHASE_PROCESS} Versão 1`);
    await expect(request).toContainText('QD-4 Item 4');
    await expect(request).toContainText('Quadro principal');
    const other = taskRow(page, 'Primeira etapa');
    await expect(other).toContainText(`${EXAMPLE_PROCESS} Versão 1`);
    await expect(other).toContainText(`QD-1 ${OTHER_CARD}`);
    await expect(other).toContainText(OTHER_BOARD);

    await page.getByLabel('Quadro').selectOption({ label: OTHER_BOARD });
    await expect(tasksTable(page).getByRole('rowheader')).toHaveText([
      'Primeira etapa',
    ]);
    await other
      .getByRole('button', { name: 'Decidir: Primeira etapa' })
      .click();
    const dialog = decisionDialog({ page, stepName: 'Primeira etapa' });
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(
      page.getByText(
        'Primeira etapa: Decisão gravada. O processo segue em instantes.',
      ),
    ).toBeVisible();
    await expect(
      page.getByText('Nenhuma tarefa esperando decisão.'),
    ).toBeVisible();
    expect(runs.lifecycleOf('card-1')).toBe('closed');

    await page.getByRole('button', { name: 'Limpar filtro' }).click();
    await request
      .getByRole('link', { name: 'QD-4 Item 4', exact: true })
      .click();
    await expect(
      page
        .getByRole('dialog', { name: 'Detalhes do card' })
        .getByLabel('Título'),
    ).toHaveValue('Item 4');
  });

  test('avisa a falha da leitura e mostra as tarefas em "Tentar de novo"', async ({
    page,
    mockScenario,
  }) => {
    await mockScenario.start('unavailable');
    await page.goto('/processos/tarefas');
    const failure = page
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível carregar as tarefas.' });
    await expect(failure).toBeVisible();

    await mockScenario.stop();
    await failure.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(failure).toHaveCount(0);
    await expect(taskRow(page, 'Preencher o pedido')).toBeVisible();
  });
});

test.describe('processos: tela "Tarefas" vazia', () => {
  test('sem etapa esperando decisão, orienta a começar pelo quadro', async ({
    page,
  }) => {
    await page.goto('/processos/tarefas');

    await expect(
      page.getByText('Nenhuma tarefa esperando decisão.'),
    ).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Ir para o quadro' }),
    ).toHaveAttribute('href', '/quadro');
    await expect(tasksTable(page)).toHaveCount(0);
  });
});
