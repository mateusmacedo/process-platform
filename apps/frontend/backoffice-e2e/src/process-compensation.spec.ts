import { expect, type Locator, type Page } from '@playwright/test';

import { announcement, openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  completeStep,
  decisionDialog,
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import {
  AFTER_ID,
  CALL_ID,
  CALL_STEP,
  CHILD_CALLER_ID,
  CHILD_CALLER_NAME,
  childCallerProcess,
} from './support/process-child';
import {
  CHARGE_ID,
  CHARGE_PROCESS,
  CHARGE_PROCESS_ID,
  CHARGE_STEP,
  COMPENSATION_PROCESS,
  COMPENSATION_PROCESS_ID,
  chargeProcess,
  contractProcess,
  RECEIPT_ID,
  RECEIPT_STEP,
  REGISTER_CONTRACT_ID,
  REGISTER_CONTRACT_STEP,
  REVIEW_CONTRACT_ID,
  REVIEW_CONTRACT_STEP,
  SIGN_CONTRACT_ID,
  SIGN_CONTRACT_STEP,
  UNDO_CHARGE,
  UNDO_REGISTER,
} from './support/process-compensation';
import { type SessionFixtures, test } from './support/session-test';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const REASON = 'Contrato duplicado';
const CANCEL_ACCEPTED =
  'Cancelamento pedido. O processo encerra quando as etapas a desfazer, se houver, terminarem.';
const UNDO_NOTE =
  'Compensação: a etapa foi concluída antes do cancelamento e precisa ser desfeita.';
const UNDO_REGISTER_STEP = `Desfazer: ${REGISTER_CONTRACT_STEP}`;
const UNDO_REVIEW_STEP = `Desfazer: ${REVIEW_CONTRACT_STEP}`;
const UNDO_CHARGE_STEP = `Desfazer: ${CHARGE_STEP}`;

type Fixtures = Pick<SessionFixtures, 'board' | 'processes' | 'runs'>;

/** O "Contrato com compensação" no "Item 4", parado em "Revisar o contrato", com o roteiro das três etapas. */
function startContract({ board, processes, runs }: Fixtures): string {
  processes.seed(contractProcess());
  runs.script({
    processId: COMPENSATION_PROCESS_ID,
    stops: [[REVIEW_CONTRACT_ID], [REGISTER_CONTRACT_ID], [SIGN_CONTRACT_ID]],
  });
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: COMPENSATION_PROCESS_ID },
  });
  return runs.startOnCard({
    cardId: CARD_ID,
    bindingKey: COMPENSATION_PROCESS_ID,
  });
}

interface CancelFromCard {
  readonly page: Page;
  readonly section: Locator;
  readonly processName: string;
  readonly reason?: string;
}

/** Cancela o processo pelo cartão, com a confirmação (e o motivo, quando dado), e espera o aviso do aceite. */
async function cancelFromCard({
  page,
  section,
  processName,
  reason,
}: CancelFromCard): Promise<void> {
  await section.getByRole('button', { name: 'Cancelar processo' }).click();
  const confirm = page.getByRole('dialog', {
    name: `Cancelar o processo ${processName}`,
  });
  if (reason !== undefined) {
    await confirm.getByLabel('Motivo (opcional)').fill(reason);
  }
  await confirm.getByRole('button', { name: 'Cancelar processo' }).click();
  await expect(announcement(page)).toHaveText(CANCEL_ACCEPTED);
}

/** Conclui "Revisar o contrato" e "Registrar o contrato" pelo cartão e cancela o processo, que ainda espera a assinatura. */
async function cancelAfterTwoSteps(
  page: Page,
  { board, processes, runs }: Fixtures,
): Promise<{ readonly runId: string; readonly section: Locator }> {
  const runId = startContract({ board, processes, runs });
  await openBoard(page);
  const section = await openCardProcess({ page, cardTitle: CARD });
  await completeStep({ page, section, stepName: REVIEW_CONTRACT_STEP });
  await completeStep({ page, section, stepName: REGISTER_CONTRACT_STEP });
  await cancelFromCard({
    page,
    section,
    processName: COMPENSATION_PROCESS,
    reason: REASON,
  });
  return { runId, section };
}

function tasksTable(page: Page): Locator {
  return page.getByRole('table', { name: 'Minhas tarefas' });
}

function taskRow(page: Page, stepName: string): Locator {
  return tasksTable(page).getByRole('row').filter({ hasText: stepName });
}

test.describe('processos: compensação no cancelamento', () => {
  test('cancelar desfaz a última etapa concluída primeiro, uma tarefa por vez, e fecha como cancelada só depois da primeira', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId, section } = await cancelAfterTwoSteps(page, {
      board,
      processes,
      runs,
    });

    await expect(situationTitle(section, 'Desfazendo etapas')).toBeVisible();
    await expect(section).toContainText(
      `A desfazer agora: 1 etapa ("${UNDO_REGISTER_STEP}")`,
    );
    const undoRegister = runStep({ section, name: UNDO_REGISTER_STEP });
    await expect(undoRegister).toContainText(UNDO_NOTE);
    await expect(
      undoRegister.getByRole('button', { name: 'Decidir a etapa' }),
    ).toBeEnabled();
    await expect(
      runStep({ section, name: SIGN_CONTRACT_STEP }).getByRole('button', {
        name: 'Decidir a etapa',
      }),
    ).toBeDisabled();
    expect(runs.world.run(runId).lifecycle).toBe('cancelling');

    await undoRegister.getByRole('button', { name: 'Decidir a etapa' }).click();
    const registerDialog = page.getByRole('dialog', {
      name: UNDO_REGISTER_STEP,
    });
    await expect(registerDialog).toContainText(UNDO_REGISTER);
    await registerDialog
      .getByRole('button', { name: 'Concluir compensação' })
      .click();
    await expect(registerDialog).toBeHidden();

    const undoReview = runStep({ section, name: UNDO_REVIEW_STEP });
    await expect(undoReview).toBeVisible();
    await expect(runStep({ section, name: UNDO_REGISTER_STEP })).toHaveCount(0);
    await expect(situationTitle(section, 'Desfazendo etapas')).toBeVisible();
    expect(runs.world.run(runId).lifecycle).toBe('cancelling');

    await undoReview.getByRole('button', { name: 'Decidir a etapa' }).click();
    const reviewDialog = page.getByRole('dialog', { name: UNDO_REVIEW_STEP });
    await reviewDialog
      .getByRole('button', { name: 'Concluir compensação' })
      .click();
    await expect(reviewDialog).toBeHidden();

    await expect.poll(() => runs.world.run(runId).lifecycle).toBe('closed');
    const closed = runs.world.run(runId);
    expect(closed.closing?.cause).toBe('cancelled');
    expect(closed.closing?.reason).toBe(REASON);
    const types = runs.timelineTypes(runId);
    expect(types[0]).toBe('run.closed.v1');
    expect(
      types.filter((type) => type.startsWith('run.compensation')).reverse(),
    ).toEqual([
      'run.compensation-started.v1',
      'run.compensation-completed.v1',
      'run.compensation-started.v1',
      'run.compensation-completed.v1',
    ]);
  });

  test('a compensação aparece em "Minhas tarefas" como "Compensação", e a janela mostra o que desfazer', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    await cancelAfterTwoSteps(page, { board, processes, runs });

    await page.goto('/processos/tarefas');

    const row = taskRow(page, UNDO_REGISTER_STEP);
    await expect(row).toContainText('Compensação');
    await row
      .getByRole('button', { name: `Decidir: ${UNDO_REGISTER_STEP}` })
      .click();
    const dialog = page.getByRole('dialog', { name: UNDO_REGISTER_STEP });
    await expect(dialog).toContainText('Compensação, na versão 1 do processo.');
    await expect(dialog).toContainText(UNDO_REGISTER);
    await dialog.getByRole('button', { name: 'Concluir compensação' }).click();

    await expect(dialog).toBeHidden();
    await expect(taskRow(page, UNDO_REVIEW_STEP)).toContainText('Compensação');
    await expect(taskRow(page, UNDO_REGISTER_STEP)).toHaveCount(0);
  });

  test('a filha cancelada junto compensa na própria execução, e a mãe fecha depois dela', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(chargeProcess());
    processes.seed(
      childCallerProcess({
        child: { id: CHARGE_PROCESS_ID, name: CHARGE_PROCESS },
      }),
    );
    runs.script({
      processId: CHARGE_PROCESS_ID,
      stops: [[CHARGE_ID], [RECEIPT_ID]],
    });
    runs.script({
      processId: CHILD_CALLER_ID,
      stops: [[{ step: CALL_ID, wait: { kind: 'child' } }], [AFTER_ID]],
    });
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: CHILD_CALLER_ID },
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: CHILD_CALLER_ID,
    });
    const childRunId = runs.childRunIdOf({ runId, stepName: CALL_STEP });
    await page.goto('/processos/tarefas');
    await taskRow(page, CHARGE_STEP)
      .getByRole('button', { name: `Decidir: ${CHARGE_STEP}` })
      .click();
    await decisionDialog({ page, stepName: CHARGE_STEP })
      .getByRole('button', { name: 'Concluir etapa' })
      .click();
    await expect(taskRow(page, RECEIPT_STEP)).toBeVisible();

    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await cancelFromCard({ page, section, processName: CHILD_CALLER_NAME });

    expect(runs.world.run(runId).lifecycle).toBe('cancelling');
    expect(runs.world.run(childRunId).lifecycle).toBe('cancelling');
    expect(
      runs.world.run(childRunId).activations.map((item) => item.stepName),
    ).toContain(UNDO_CHARGE_STEP);
    expect(
      runs.world
        .run(runId)
        .activations.some((item) => item.compensationOf !== undefined),
    ).toBe(false);

    await page.goto('/processos/tarefas');
    const row = taskRow(page, UNDO_CHARGE_STEP);
    await expect(row).toContainText('Compensação');
    await row
      .getByRole('button', { name: `Decidir: ${UNDO_CHARGE_STEP}` })
      .click();
    const dialog = page.getByRole('dialog', { name: UNDO_CHARGE_STEP });
    await expect(dialog).toContainText(UNDO_CHARGE);
    await dialog.getByRole('button', { name: 'Concluir compensação' }).click();
    await expect(dialog).toBeHidden();

    await expect.poll(() => runs.world.run(runId).lifecycle).toBe('closed');
    expect(runs.world.run(childRunId).closing?.cause).toBe('cancelled');
    expect(runs.world.run(runId).closing?.cause).toBe('cancelled');
    expect(runs.timelineTypes(childRunId)).toEqual(
      expect.arrayContaining([
        'run.compensation-started.v1',
        'run.compensation-completed.v1',
      ]),
    );
    expect(runs.timelineTypes(runId)).toContain('run.child-closed.v1');
  });
});
