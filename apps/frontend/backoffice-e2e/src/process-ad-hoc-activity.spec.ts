import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { BUYERS_ROLE, E2E_PERSON } from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import { completeStep, openCardProcess } from './support/card-process-screen';
import {
  PREPARE_ID,
  PREPARE_STEP,
  WAITS_PROCESS_ID,
  waitsProcess,
} from './support/process-waits';
import { expectCurrentStep } from './support/run-diagram-screen';
import { type SessionFixtures, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const ACTIVITY = 'Ligar para o fornecedor';
const INSTRUCTIONS = 'Confirmar se o prazo de entrega continua valendo.';
const ADD = 'Adicionar atividade avulsa';
const ADDED =
  'Atividade avulsa pedida. Ela aparece nesta tela e nas tarefas de quem a faz em instantes.';
const CANCELLED =
  'Cancelamento da atividade avulsa pedido. Ela sai das tarefas em instantes.';

type RunFixtures = Pick<SessionFixtures, 'board' | 'processes' | 'runs'>;

/** O "Envio com esperas" no "Item 4", com uma etapa só no roteiro: depois dela, o desenho acaba. */
function startRun({ board, processes, runs }: RunFixtures): string {
  processes.seed(waitsProcess());
  runs.script({ processId: WAITS_PROCESS_ID, stops: [[PREPARE_ID]] });
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: WAITS_PROCESS_ID },
  });
  return runs.startOnCard({ cardId: CARD_ID, bindingKey: WAITS_PROCESS_ID });
}

function activities(page: Page): Locator {
  return page.getByRole('region', { name: 'Atividades avulsas' });
}

async function openRun(page: Page, runId: string): Promise<void> {
  await page.goto(`/processos/execucao?run=${runId}`);
  await expectCurrentStep({ page, step: PREPARE_STEP });
}

/** Pede a atividade para o papel Compras, com as instruções, e espera ela aparecer entre as abertas. */
async function addActivity(page: Page): Promise<void> {
  await page.getByRole('button', { name: ADD }).click();
  const dialog = page.getByRole('dialog', { name: ADD });
  const confirm = dialog.getByRole('button', { name: 'Adicionar' });
  await expect(confirm).toBeDisabled();
  await dialog.getByLabel('O que fazer').fill(ACTIVITY);
  await dialog.getByLabel('Instruções (opcional)').fill(INSTRUCTIONS);
  await dialog.getByRole('checkbox', { name: BUYERS_ROLE.name }).check();
  await confirm.click();

  await expect(dialog).toBeHidden();
  await expect(page.getByText(ADDED)).toBeVisible();
  await expect(activities(page)).toContainText(ACTIVITY);
}

test.beforeEach(({ board }) => {
  board.defineRole(BUYERS_ROLE);
  board.giveRoles({
    personId: E2E_PERSON.personId,
    roleIds: [BUYERS_ROLE.id],
  });
});

test.describe('processos: atividade avulsa da execução', () => {
  test('quem conduz a execução adiciona a atividade, a pessoa a conclui pelo cartão e o processo só termina depois dela', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startRun({ board, processes, runs });
    await openRun(page, runId);
    await addActivity(page);
    await expectCurrentStep({ page, step: PREPARE_STEP });

    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completeStep({ page, section, stepName: PREPARE_STEP });
    await expect(section).toContainText(ACTIVITY);
    expect(runs.lifecycleOf(CARD_ID)).toBe('active');
    await completeStep({ page, section, stepName: ACTIVITY });

    await expect
      .poll(() => runs.world.run(runId).closing?.cause)
      .toBe('completed');
    expect(runs.timelineTypes(runId)).toEqual(
      expect.arrayContaining([
        'run.ad-hoc-activity-requested.v1',
        'task.dispatched.v1',
        'run.step-decided.v1',
        'run.closed.v1',
      ]),
    );
  });

  test('a atividade aparece nas tarefas como avulsa, com as instruções', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    await openRun(page, startRun({ board, processes, runs }));
    await addActivity(page);

    await page.goto('/processos/tarefas');
    const row = page.getByRole('row', { name: new RegExp(ACTIVITY) });
    await expect(row).toContainText('Avulsa');
    await row.getByRole('button', { name: /^Decidir/ }).click();
    const dialog = page.getByRole('dialog', { name: `Decidir: ${ACTIVITY}` });
    await expect(dialog).toContainText(INSTRUCTIONS);
    await expect(dialog.getByLabel('Resposta')).toBeVisible();
    await expect(dialog.getByLabel('Arquivo')).toBeVisible();
  });

  test('cancelar a atividade a tira da execução, e a linha do tempo conta o que houve', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startRun({ board, processes, runs });
    await openRun(page, runId);
    await addActivity(page);

    await activities(page)
      .getByRole('button', { name: `Cancelar a atividade ${ACTIVITY}` })
      .click();
    const dialog = page.getByRole('dialog', {
      name: `Cancelar a atividade "${ACTIVITY}"`,
    });
    await dialog.getByRole('button', { name: 'Cancelar atividade' }).click();

    await expect(dialog).toBeHidden();
    await expect(page.getByText(CANCELLED)).toBeVisible();
    await expect(activities(page)).not.toContainText(ACTIVITY);
    expect(runs.openStepNames(CARD_ID)).toEqual([PREPARE_STEP]);
    expect(runs.timelineTypes(runId)).toEqual(
      expect.arrayContaining([
        'run.ad-hoc-activity-cancel-requested.v1',
        'task.withdrawn.v1',
      ]),
    );
  });
});
