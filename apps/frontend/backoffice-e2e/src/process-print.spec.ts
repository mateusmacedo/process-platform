import { expect, type Page } from '@playwright/test';

import { seedBinding } from './support/board-setup';
import { openEditor, toolbar } from './support/process-editor-screen';
import {
  BLANK_SUBPROCESS,
  CUT_FLOW,
  countPrints,
  finishPrinting,
  previewSheet,
  printCount,
  printDialog,
  printedSheets,
  REVIEW_ID,
  REVIEW_STEP,
  TALL_PROCESS_ID,
  tallProcess,
} from './support/process-print';
import { singleStepSimulation } from './support/process-service/simulation-answers';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const EDITOR_ADDRESS = `/processos?processo=${TALL_PROCESS_ID}`;
const CARD_ID = 'item-4';
const FIRST_SHEET = 'Folha 1 de 2, Processo principal';
const SECOND_SHEET = 'Folha 2 de 2, Processo principal';
const TWO_SHEETS = 'A impressão tem 2 folhas.';
const LEAVES = `A: ${CUT_FLOW}, continua na folha 2`;
const ARRIVES = `A: ${CUT_FLOW}, vem da folha 1`;

async function openPrintFromEditor(page: Page) {
  await toolbar(page).getByRole('button', { name: 'Imprimir' }).click();
  await expect(printDialog(page)).toBeVisible();
}

async function openTallProcess(page: Page) {
  await openEditor(page, { address: EDITOR_ADDRESS, block: REVIEW_STEP });
  await openPrintFromEditor(page);
}

/** Cada folha mostra só o lado dela do par: a letra é a mesma, e o número é o da outra folha. */
async function expectPairOfSymbols(page: Page) {
  const first = previewSheet(page, FIRST_SHEET);
  await expect(first.getByText(LEAVES)).toHaveCount(1);
  await expect(first.getByText('folha 2', { exact: true })).toBeVisible();
  await expect(first.getByText(ARRIVES)).toHaveCount(0);

  await printDialog(page)
    .getByRole('button', { name: 'Próxima folha' })
    .click();
  const second = previewSheet(page, SECOND_SHEET);
  await expect(second.getByText(ARRIVES)).toHaveCount(1);
  await expect(second.getByText('folha 1', { exact: true })).toBeVisible();
  await expect(second.getByText(LEAVES)).toHaveCount(0);
}

test.describe('processos: impressão do diagrama', () => {
  test('o processo de duas folhas mostra os dois símbolos do par da ligação cortada', async ({
    page,
    processes,
  }) => {
    processes.seed(tallProcess());
    await openTallProcess(page);

    await expect(printDialog(page).getByText(TWO_SHEETS)).toBeVisible();
    await expectPairOfSymbols(page);

    await printDialog(page).getByLabel('Escala').selectOption('50');
    await expect(
      printDialog(page).getByText('A impressão tem 1 folha.'),
    ).toBeVisible();
    await expect(
      printDialog(page).getByText(/continua na folha|vem da folha/),
    ).toHaveCount(0);
  });

  test('o processo que cabe numa folha não mostra símbolo nenhum', async ({
    page,
  }) => {
    await openEditor(page);
    await openPrintFromEditor(page);

    await expect(
      printDialog(page).getByText('A impressão tem 1 folha.'),
    ).toBeVisible();
    await expect(
      previewSheet(page, 'Folha 1 de 1, Processo principal'),
    ).toBeVisible();
    await expect(
      printDialog(page).getByText(/continua na folha|vem da folha/),
    ).toHaveCount(0);
  });

  test('avisa do nível sem elementos e só imprime com alguma folha', async ({
    page,
    processes,
  }) => {
    processes.seed(tallProcess());
    await openTallProcess(page);
    const dialog = printDialog(page);
    const print = dialog.getByRole('button', { name: 'Imprimir' });
    await expect(print).toBeEnabled();

    await dialog.getByLabel(BLANK_SUBPROCESS, { exact: true }).check();
    await dialog.getByLabel('Processo principal', { exact: true }).uncheck();

    await expect(
      dialog.getByText('este nível não tem elementos para imprimir'),
    ).toContainText(BLANK_SUBPROCESS);
    await expect(print).toBeDisabled();
  });

  test('no papel saem só as folhas, e a tela volta depois da impressão', async ({
    page,
    processes,
  }) => {
    await countPrints(page);
    processes.seed(tallProcess());
    await openTallProcess(page);
    const dialog = printDialog(page);
    const print = dialog.getByRole('button', { name: 'Imprimir' });

    await print.click();
    await expect.poll(() => printCount(page)).toBe(1);

    await page.emulateMedia({ media: 'print' });
    await expect(printedSheets(page)).toHaveCount(2);
    await expect(printedSheets(page).first()).toBeVisible();
    await expect(dialog).toBeHidden();
    await expect(toolbar(page)).toBeHidden();

    await page.emulateMedia({ media: 'screen' });
    await finishPrinting(page);
    await expect(printedSheets(page)).toHaveCount(0);
    await expect(dialog).toBeVisible();
    await expect(print).toBeEnabled();
  });

  test('o diagrama da execução sai com as marcas e com o par de símbolos', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(tallProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: TALL_PROCESS_ID },
    });
    runs.script({ processId: TALL_PROCESS_ID, stops: [[REVIEW_ID]] });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: TALL_PROCESS_ID,
    });
    await page.goto(`/processos/execucao?run=${runId}`);
    await expectCurrentStep({ page, step: REVIEW_STEP });

    await page.getByRole('button', { name: 'Imprimir' }).click();

    await expect(printDialog(page).getByText(TWO_SHEETS)).toBeVisible();
    await expect(
      previewSheet(page, FIRST_SHEET).getByText('Etapa atual'),
    ).toHaveCount(1);
    await expectPairOfSymbols(page);
  });

  test('a simulação, que já abre numa janela, não oferece a impressão', async ({
    page,
    processes,
  }) => {
    processes.answerSimulation(
      singleStepSimulation({ step: 'task-1', name: 'Primeira etapa' }),
    );
    await openEditor(page);
    await toolbar(page).getByRole('button', { name: 'Simular' }).click();

    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await expect(runDiagram(page)).toBeVisible();
    await expect(
      simulation.getByRole('button', { name: 'Imprimir' }),
    ).toHaveCount(0);
  });
});
