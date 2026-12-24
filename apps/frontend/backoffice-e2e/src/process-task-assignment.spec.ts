import { expect, type Locator, type Page } from '@playwright/test';
import { openBoard } from './support/board-screen';
import {
  BUYERS_ROLE,
  E2E_PERSON,
  OTHER_PERSON,
} from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import { decisionDialog, openCardProcess } from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import type { ScriptStep } from './support/execution/run-scripts';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { SIGNED_IN_OTHER_PERSON, test } from './support/session-test';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const STEP = 'Primeira etapa';
const BUYERS = `Papel ${BUYERS_ROLE.name}`;
const EMPTY_INBOX = 'Nenhuma tarefa para você neste espaço.';
const OF_THE_ROLE: ScriptStep = {
  step: 'task-1',
  assignee: { kind: 'role', id: BUYERS_ROLE.id },
};

function inbox(page: Page): Locator {
  return page.getByRole('table', { name: 'Minhas tarefas' });
}

function stepRow(page: Page): Locator {
  return inbox(page).getByRole('row').filter({ hasText: STEP });
}

function stepButton(row: Locator, label: string): Locator {
  return row.getByRole('button', { name: `${label}: ${STEP}` });
}

interface StepStart {
  readonly runs: ProcessRuns;
  readonly step: ScriptStep;
}

/** Começa no card a execução do processo da base parada na etapa dada e devolve o id da tarefa dela. */
function startStep({ runs, step }: StepStart): string {
  runs.script({ processId: MAIN_PROCESS_ID, stops: [[step]] });
  runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
  return runs.taskIdOf({ cardId: CARD_ID, stepName: STEP });
}

interface Reassignment {
  readonly page: Page;
  readonly destination: string;
  readonly field: 'Papel' | 'Pessoa';
  readonly chosen: string;
}

/** Reatribui a tarefa da etapa pela janela "Reatribuir" da caixa. */
async function reassign({
  page,
  destination,
  field,
  chosen,
}: Reassignment): Promise<void> {
  await stepButton(stepRow(page), 'Reatribuir').click();
  const dialog = page.getByRole('dialog', { name: `Reatribuir: ${STEP}` });
  await dialog.getByLabel('Para quem').selectOption({ label: destination });
  await dialog.getByLabel(field).selectOption({ label: chosen });
  await dialog.getByRole('button', { name: 'Reatribuir', exact: true }).click();
  await expect(dialog).toBeHidden();
  await expect(page.getByText(`${STEP}: tarefa reatribuída.`)).toBeVisible();
}

test.describe('processos: tarefas atribuídas a pessoas e papéis', () => {
  test.beforeEach(({ board }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: MAIN_PROCESS_ID },
    });
    board.defineRole(BUYERS_ROLE);
    board.giveRoles({
      personId: E2E_PERSON.personId,
      roleIds: [BUYERS_ROLE.id],
    });
  });

  test('quem tem o papel vê a tarefa na caixa, assume e decide', async ({
    page,
    runs,
  }) => {
    const taskId = startStep({ runs, step: OF_THE_ROLE });

    await page.goto('/processos/tarefas');
    const row = stepRow(page);
    await expect(row).toContainText(BUYERS);
    await expect(row).toContainText('Ninguém');
    await stepButton(row, 'Assumir').click();
    await expect(
      page.getByText(
        `${STEP}: tarefa assumida. Ela fica com você até decidir ou devolver.`,
      ),
    ).toBeVisible();
    await expect(stepButton(row, 'Devolver')).toBeVisible();
    await expect(row).toContainText('Você');
    expect(runs.taskById(taskId).claim?.personId).toBe(E2E_PERSON.personId);

    await stepButton(row, 'Decidir').click();
    const dialog = decisionDialog({ page, stepName: STEP });
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(
      page.getByText(
        `${STEP}: Decisão gravada. O processo segue em instantes.`,
      ),
    ).toBeVisible();
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();
    expect(runs.taskById(taskId).decision?.decidedBy).toBe(E2E_PERSON.personId);
    expect(runs.lifecycleOf(CARD_ID)).toBe('closed');
  });

  test('quem não tem o papel não vê a tarefa na caixa, na visão "Etapas" nem no card', async ({
    page,
    runs,
    signIn,
  }) => {
    startStep({ runs, step: OF_THE_ROLE });
    await signIn(SIGNED_IN_OTHER_PERSON);

    await page.goto('/processos/tarefas');
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();

    await openBoard(page);
    await page.getByRole('button', { name: 'Etapas' }).click();
    await expect(
      page.getByText('Nenhuma etapa pendente no quadro.'),
    ).toBeVisible();

    await page.getByRole('button', { name: 'Quadro', exact: true }).click();
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText(
      'Esta etapa é de outra pessoa ou de um papel que você não tem neste espaço.',
    );
    await expect(
      section.getByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveCount(0);
  });

  test('o papel ganho vale na leitura seguinte da caixa', async ({
    page,
    board,
    runs,
    signIn,
  }) => {
    startStep({ runs, step: OF_THE_ROLE });
    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();

    board.giveRoles({
      personId: OTHER_PERSON.personId,
      roleIds: [BUYERS_ROLE.id],
    });
    await page.reload();

    const row = stepRow(page);
    await expect(row).toContainText(BUYERS);
    await expect(stepButton(row, 'Assumir')).toBeVisible();
    await expect(stepButton(row, 'Reatribuir')).toHaveCount(0);
  });

  test('a tarefa assumida por outra pessoa fica sem assumir nem decidir', async ({
    page,
    board,
    runs,
  }) => {
    board.giveRoles({
      personId: OTHER_PERSON.personId,
      roleIds: [BUYERS_ROLE.id],
    });
    const taskId = startStep({ runs, step: OF_THE_ROLE });
    runs.claimAs({ taskId, personId: OTHER_PERSON.personId });

    await page.goto('/processos/tarefas');

    const row = stepRow(page);
    await expect(row).toContainText(OTHER_PERSON.name);
    await expect(stepButton(row, 'Assumir')).toHaveCount(0);
    await expect(stepButton(row, 'Decidir')).toHaveCount(0);
    await expect(stepButton(row, 'Reatribuir')).toBeVisible();
  });

  test('a tarefa com o prazo vencido aparece como vencida, sem assumir nem decidir', async ({
    page,
    runs,
  }) => {
    startStep({
      runs,
      step: { step: 'task-1', dueAt: '2026-01-05T12:00:00Z' },
    });

    await page.goto('/processos/tarefas');

    const row = stepRow(page);
    await expect(row).toContainText('Vencido em');
    await expect(row).toContainText('Vencida');
    await expect(stepButton(row, 'Assumir')).toHaveCount(0);
    await expect(stepButton(row, 'Decidir')).toHaveCount(0);
  });

  test('a decisão que chega depois do vencimento é recusada', async ({
    page,
    runs,
  }) => {
    const taskId = startStep({ runs, step: { step: 'task-1' } });
    await page.goto('/processos/tarefas');
    await stepButton(stepRow(page), 'Decidir').click();
    const dialog = decisionDialog({ page, stepName: STEP });
    await expect(dialog).toBeVisible();

    runs.expire(taskId);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(
      dialog
        .getByRole('alert')
        .filter({ hasText: 'O prazo desta tarefa venceu' }),
    ).toContainText(
      'O prazo desta tarefa venceu: o processo segue pelo caminho de vencimento.',
    );
    expect(runs.taskById(taskId).state).toBe('expired');
    expect(runs.taskById(taskId).decision).toBeNull();
  });

  test('quem distribui as tarefas reatribui a um papel e a uma pessoa, e a pessoa a recebe na caixa', async ({
    page,
    runs,
    signIn,
  }) => {
    const taskId = startStep({ runs, step: { step: 'task-1' } });
    await page.goto('/processos/tarefas');
    await expect(stepRow(page)).toContainText('Qualquer membro');

    await reassign({
      page,
      destination: 'Um papel do espaço',
      field: 'Papel',
      chosen: BUYERS_ROLE.name,
    });
    await expect(stepRow(page)).toContainText(BUYERS);
    expect(runs.taskById(taskId).assignee).toEqual({
      kind: 'role',
      id: BUYERS_ROLE.id,
    });

    await reassign({
      page,
      destination: 'Uma pessoa do espaço',
      field: 'Pessoa',
      chosen: OTHER_PERSON.name,
    });
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();
    expect(runs.taskById(taskId).assignee).toEqual({
      kind: 'person',
      id: OTHER_PERSON.personId,
    });

    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');
    const row = stepRow(page);
    await expect(row).toContainText('Você');
    await expect(stepButton(row, 'Assumir')).toBeVisible();
    await expect(stepButton(row, 'Reatribuir')).toHaveCount(0);
  });

  test('quem distribui as tarefas reatribui pelo card a tarefa de outra pessoa', async ({
    page,
    runs,
  }) => {
    const taskId = startStep({
      runs,
      step: {
        step: 'task-1',
        assignee: { kind: 'person', id: OTHER_PERSON.personId },
      },
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText('Aguardando decisão');
    await expect(
      section.getByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveCount(0);

    await section.getByRole('button', { name: 'Reatribuir a etapa' }).click();
    const dialog = page.getByRole('dialog', { name: `Reatribuir: ${STEP}` });
    await dialog
      .getByLabel('Para quem')
      .selectOption({ label: 'Qualquer membro com a permissão' });
    await dialog
      .getByRole('button', { name: 'Reatribuir', exact: true })
      .click();

    await expect(dialog).toBeHidden();
    expect(runs.taskById(taskId).assignee).toEqual({
      kind: 'anyone',
      id: null,
    });
    await expect(
      section.getByRole('button', { name: 'Decidir a etapa' }),
    ).toBeVisible();
  });
});
