import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  completeStep,
  openCardProcess,
  openStepDecision,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import { PURCHASE_PROCESS, purchaseProcess } from './support/process-documents';
import {
  approvePurchase,
  completePurchaseRequest,
} from './support/purchase-flow';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const PURCHASE_ID = 'process-purchase';
const INNER_STEP = 'Conferir os dados';
const INNER_STEP_REF = 'payment/pay-check';

test.describe('processos: subprocesso embutido na execução', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
  });

  test('depois dos caminhos em paralelo, a etapa de dentro do subprocesso é decidida no card e o processo termina', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completePurchaseRequest({ page, section });
    await approvePurchase({ page, section });

    await expect(section).toContainText(
      'A etapa "Pedir cotações", "Reservar o orçamento" espera uma pessoa decidir.',
    );
    await completeStep({ page, section, stepName: 'Pedir cotações' });
    await expect(runStep({ section, name: 'Pedir cotações' })).toHaveCount(0);
    await expect(
      runStep({ section, name: 'Reservar o orçamento' }),
    ).toBeVisible();
    await completeStep({ page, section, stepName: 'Reservar o orçamento' });

    const dialog = await openStepDecision({
      page,
      section,
      stepName: INNER_STEP,
    });
    await expect(dialog).toContainText('Etapa, na versão 1 do processo.');
    const inner = runs.world.tasks.find((task) => task.stepName === INNER_STEP);
    expect(inner?.step).toBe(INNER_STEP_REF);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(situationTitle(section, 'Movimento salvo')).toBeVisible();
    await expect(section).toContainText('O processo terminou: Concluído.');
    expect(runs.lifecycleOf(CARD_ID)).toBe('closed');
  });

  test('o diagrama abre o subprocesso e marca a etapa atual dentro dele, e a tela "Tarefas" lista a etapa', async ({
    page,
    runs,
  }) => {
    runs.script({ processId: PURCHASE_ID, stops: [[INNER_STEP_REF]] });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: PURCHASE_ID,
    });

    await page.goto(`/processos/execucao?run=${runId}`);
    await expect(
      page.getByRole('heading', { level: 2, name: PURCHASE_PROCESS }),
    ).toBeVisible();
    await page.getByRole('button', { name: 'Organizar' }).click();
    await runDiagram(page)
      .getByRole('button', { name: 'Abrir Pagamento' })
      .click();

    const levels = page.getByRole('navigation', {
      name: 'Níveis do processo',
    });
    await expect(levels).toContainText('Pagamento');
    await expectCurrentStep({ page, step: INNER_STEP });

    await page.goto('/processos/tarefas');
    const row = page
      .getByRole('table', { name: 'Tarefas esperando decisão' })
      .getByRole('row')
      .filter({ hasText: INNER_STEP });
    await expect(row.getByRole('rowheader')).toHaveText(INNER_STEP);
    await expect(row).toContainText(`${PURCHASE_PROCESS} Versão 1`);
    await expect(row).toContainText('Etapa');
  });
});
