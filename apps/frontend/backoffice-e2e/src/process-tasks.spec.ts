import { expect, type Locator, type Page } from '@playwright/test';

import { boardOf, E2E_PERSON } from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import { decisionDialog } from './support/card-process-screen';
import {
  EXAMPLE_PROCESS,
  MAIN_PROCESS_ID,
  PURCHASE_PROCESS,
  purchaseProcess,
} from './support/process-documents';
import {
  E2E_WORKSPACE,
  SIGNED_IN_OTHER_PERSON,
  test,
} from './support/session-test';
import { openByMenu } from './support/side-menu';
import { inWorkspace } from './support/workspaces';

const PURCHASE_ID = 'process-purchase';
const OTHER_BOARD = 'Pessoas';
const OTHER_CARD = 'Admissão da Marina';
const OTHER_CARD_ID = 'card-1';
const STEP = 'Primeira etapa';
const HIGHEST = '0 (a mais alta)';
const DEFAULT = '5 (padrão)';
const TASK_COLUMNS = [
  'Etapa',
  'Tipo',
  'Processo',
  'Cartão',
  'Quadro',
  'Prioridade',
  'Estado',
  'Responsável',
  'Dono efetivo',
  'Prazo',
  'Esperando desde',
  'Histórico',
  'Ações',
];

function tasksTable(page: Page): Locator {
  return page.getByRole('table', { name: 'Minhas tarefas' });
}

function taskRow(page: Page, stepName: string): Locator {
  return tasksTable(page).getByRole('row').filter({ hasText: stepName });
}

function priorityButton(page: Page): Locator {
  return taskRow(page, STEP).getByRole('button', {
    name: `Alterar prioridade: ${STEP}`,
  });
}

function priorityDialog(page: Page): Locator {
  return page.getByRole('dialog', { name: `Alterar prioridade: ${STEP}` });
}

function confirmPriority(page: Page): Locator {
  return priorityDialog(page).getByRole('button', {
    name: 'Alterar prioridade',
    exact: true,
  });
}

/** Escolhe a prioridade da etapa na janela já aberta. */
async function choosePriority(page: Page, label: string): Promise<void> {
  await priorityDialog(page)
    .getByLabel('Prioridade', { exact: true })
    .selectOption({ label });
}

/** Altera a prioridade da etapa pela janela da caixa. */
async function changePriority(page: Page, label: string): Promise<void> {
  await priorityButton(page).click();
  await choosePriority(page, label);
  await confirmPriority(page).click();
  await expect(priorityDialog(page)).toBeHidden();
  await expect(taskRow(page, STEP)).toContainText(label);
}

interface TaskAttributes {
  readonly state: string;
  readonly priority: number;
  readonly activityState: string;
  readonly actualOwner: string | null;
}

/** A tarefa que já saiu da caixa, lida pela origem do painel, onde o falso do `task` responde e o contrato confere. */
async function readTask(page: Page, taskId: string): Promise<TaskAttributes> {
  const url = `/panel-api/v1/workspaces/${E2E_WORKSPACE.id}/tasks/${taskId}`;
  return page.evaluate(async (address) => {
    const response = await fetch(address);
    const task = (await response.json()) as TaskAttributes;
    const { state, priority, activityState, actualOwner } = task;
    return { state, priority, activityState, actualOwner };
  }, url);
}

test.describe('processos: tela "Minhas tarefas"', () => {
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
    runs.startOnCard({ cardId: OTHER_CARD_ID, bindingKey: MAIN_PROCESS_ID });
  });

  test('lista as tarefas da pessoa nos quadros do espaço, decide e leva ao card', async ({
    page,
    runs,
  }) => {
    const taskId = runs.taskIdOf({ cardId: OTHER_CARD_ID, stepName: STEP });
    await page.goto('/');
    await openByMenu({ page, group: 'Processos', item: 'Minhas tarefas' });

    await expect(
      page.getByRole('heading', { level: 1, name: 'Minhas tarefas' }),
    ).toBeVisible();
    await expect(tasksTable(page).getByRole('columnheader')).toHaveText(
      TASK_COLUMNS,
    );
    const request = taskRow(page, 'Preencher o pedido');
    await expect(request).toContainText('Tarefa humana');
    await expect(request).toContainText(`${PURCHASE_PROCESS} Versão 1`);
    await expect(request).toContainText('QD-4 Item 4');
    await expect(request).toContainText('Quadro principal');
    await expect(request).toContainText(DEFAULT);
    await expect(request).toContainText('Ativa');
    await expect(request).toContainText('Qualquer membro');
    await expect(request).toContainText('Ninguém');
    await expect(request).toContainText('Sem prazo');
    const other = taskRow(page, STEP);
    await expect(other).toContainText(`${EXAMPLE_PROCESS} Versão 1`);
    await expect(other).toContainText(`QD-1 ${OTHER_CARD}`);
    await expect(other).toContainText(OTHER_BOARD);
    await expect(page.getByLabel('Quadro')).toHaveCount(0);

    await other.getByRole('button', { name: `Decidir: ${STEP}` }).click();
    const dialog = decisionDialog({ page, stepName: STEP });
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(
      page.getByText(
        `${STEP}: Decisão gravada. O processo segue em instantes.`,
      ),
    ).toBeVisible();
    await expect(tasksTable(page).getByRole('rowheader')).toHaveText([
      'Preencher o pedido',
    ]);
    expect(runs.lifecycleOf(OTHER_CARD_ID)).toBe('closed');
    expect(await readTask(page, taskId)).toEqual({
      state: 'decided',
      priority: 5,
      activityState: 'completed',
      actualOwner: E2E_PERSON.personId,
    });

    await request
      .getByRole('link', { name: 'QD-4 Item 4', exact: true })
      .click();
    await expect(
      page
        .getByRole('dialog', { name: 'Detalhes do card' })
        .getByLabel('Título'),
    ).toHaveValue('Item 4');
  });

  test('quem distribui as tarefas altera a prioridade pelo teclado, e o histórico mostra a mudança', async ({
    page,
  }) => {
    await page.goto('/processos/tarefas');
    const row = taskRow(page, STEP);
    await expect(row).toContainText(DEFAULT);

    await priorityButton(page).press('Enter');
    await expect(confirmPriority(page)).toBeDisabled();
    await choosePriority(page, HIGHEST);
    await expect(confirmPriority(page)).toBeEnabled();
    await confirmPriority(page).press('Enter');

    await expect(priorityDialog(page)).toBeHidden();
    await expect(
      page.getByText(`${STEP}: prioridade alterada para ${HIGHEST}.`),
    ).toBeVisible();
    await expect(row).toContainText(HIGHEST);
    await row.getByText('Histórico', { exact: true }).click();
    await expect(row.getByRole('listitem')).toHaveText([
      /^Prioridade alterada para 0 \(a mais alta\) por Você,/,
      /^Tarefa aberta por Sistema,/,
    ]);
  });

  test('quem não distribui as tarefas vê a prioridade que mudou, sem a ação de alterá-la', async ({
    page,
    signIn,
  }) => {
    await page.goto('/processos/tarefas');
    await changePriority(page, HIGHEST);

    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');

    const row = taskRow(page, STEP);
    await expect(row).toContainText(HIGHEST);
    await expect(row).toContainText('Ativa');
    await expect(
      row.getByRole('button', { name: `Assumir: ${STEP}` }),
    ).toBeVisible();
    await expect(priorityButton(page)).toHaveCount(0);
  });

  test('a prioridade que chega depois do vencimento da tarefa é recusada na janela', async ({
    page,
    runs,
  }) => {
    const taskId = runs.taskIdOf({ cardId: OTHER_CARD_ID, stepName: STEP });
    await page.goto('/processos/tarefas');
    await priorityButton(page).click();
    await choosePriority(page, HIGHEST);

    runs.expire(taskId);
    await confirmPriority(page).click();
    await expect(
      priorityDialog(page)
        .getByRole('alert')
        .filter({ hasText: 'alterada por outra pessoa' }),
    ).toBeVisible();
    await confirmPriority(page).click();

    await expect(
      priorityDialog(page)
        .getByRole('alert')
        .filter({ hasText: 'O prazo desta tarefa venceu' }),
    ).toBeVisible();
    expect(await readTask(page, taskId)).toEqual({
      state: 'expired',
      priority: 5,
      activityState: 'terminated',
      actualOwner: null,
    });
  });

  test('filtra pela prioridade as tarefas da caixa', async ({ page }) => {
    await page.goto('/processos/tarefas');
    await changePriority(page, HIGHEST);
    const steps = tasksTable(page).getByRole('rowheader');
    const filter = page.getByLabel('Filtrar por prioridade');

    await filter.selectOption({ label: HIGHEST });
    await expect(steps).toHaveText([STEP]);
    await expect(
      page.getByText(`2 tarefas abertas, 1 com a prioridade ${HIGHEST}`),
    ).toBeVisible();

    await filter.selectOption({ label: '10 (a mais baixa)' });
    await expect(
      page.getByText('Nenhuma das tarefas lidas tem esta prioridade.'),
    ).toBeVisible();

    await filter.selectOption({ label: 'Todas' });
    await expect(steps).toHaveCount(2);
  });

  test('avisa a falha da leitura e mostra as tarefas em "Tentar de novo"', async ({
    page,
    mockScenario,
  }) => {
    await mockScenario.start('unavailable');
    await page.goto('/processos/tarefas');
    const failure = page
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível carregar as suas tarefas.' });
    await expect(failure).toBeVisible();

    await mockScenario.stop();
    await failure.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(failure).toHaveCount(0);
    await expect(taskRow(page, 'Preencher o pedido')).toBeVisible();
  });
});

test.describe('processos: tela "Minhas tarefas" vazia', () => {
  test('sem tarefa para a pessoa, orienta a começar pelo quadro', async ({
    page,
  }) => {
    await page.goto('/processos/tarefas');

    await expect(
      page.getByText('Nenhuma tarefa para você neste espaço.'),
    ).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Ir para o quadro' }),
    ).toHaveAttribute('href', inWorkspace('/quadro'));
    await expect(tasksTable(page)).toHaveCount(0);
  });
});
