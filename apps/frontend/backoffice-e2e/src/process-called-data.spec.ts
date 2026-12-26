import { expect } from '@playwright/test';

import { seedBinding } from './support/board-setup';
import { insertBlock, savedBlock } from './support/process-assembly-screen';
import {
  AMOUNT_INPUT,
  PAYMENT_PROCESS,
  PAYMENT_PROCESS_ID,
  PAYMENT_STEP,
  PAYMENT_STEP_ID,
  paymentProcess,
} from './support/process-called-data';
import {
  MAIN_PROCESS_ID,
  unpublishedInitialProcess,
} from './support/process-documents';
import { issueStatus, openEditor } from './support/process-editor-screen';
import { publish, saveDraft } from './support/process-workspace-screen';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import { expectCurrentStep } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CALL_STEP = 'Cobrar o pagamento';
const CARD_ID = 'item-4';

test.describe('processos: chamada de outro processo com dados', () => {
  test('a tela diz o que a versão chamada lê, a entrada é mandada, e a execução filha diz o que recebeu', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(unpublishedInitialProcess());
    processes.seed(paymentProcess());
    await openEditor(page);

    const panel = await insertBlock({
      page,
      from: 'Primeira etapa',
      to: 'Fim',
      kind: /^Subprocesso/,
      title: CALL_STEP,
    });
    await panel
      .getByLabel('Desenho do subprocesso')
      .selectOption({ label: `${PAYMENT_PROCESS}, versão 1` });
    await expect(panel).toContainText(
      `Entradas que ${PAYMENT_PROCESS} lê da chamada`,
    );
    await panel
      .getByRole('button', { name: `Adicionar a entrada ${AMOUNT_INPUT}` })
      .click();
    await panel.getByLabel(`Expressão da entrada ${AMOUNT_INPUT}`).fill('1500');
    await expect(panel.getByText('Na lista', { exact: true })).toBeVisible();
    await expect(issueStatus(page)).toHaveText('Sem problemas');
    await saveDraft(page);
    const call = savedBlock(processes, CALL_STEP);
    expect(call.data).toMatchObject({
      called: { definitionId: PAYMENT_PROCESS_ID, version: 1 },
      dataInputs: [{ key: AMOUNT_INPUT, expression: '1500' }],
    });
    await publish(page, 1);

    runs.script({
      processId: MAIN_PROCESS_ID,
      stops: [[{ step: call.id, wait: { kind: 'child' } }]],
    });
    runs.script({ processId: PAYMENT_PROCESS_ID, stops: [[PAYMENT_STEP_ID]] });
    seedBinding({
      board,
      binding: { triggerColumnId: 'doing', processId: MAIN_PROCESS_ID },
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: MAIN_PROCESS_ID,
    });
    await openRun(page, runs.childRunIdOf({ runId, stepName: CALL_STEP }));

    await expectCurrentStep({ page, step: PAYMENT_STEP });
    await expect(await openRunTimeline(page)).toContainText(
      `Dados da chamada recebidos: ${AMOUNT_INPUT}`,
    );
  });
});
