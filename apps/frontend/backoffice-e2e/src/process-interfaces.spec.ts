import { expect } from '@playwright/test';

import {
  type BoundarySample,
  pathOf,
  RESERVE,
  RESERVE_STEP,
  STOCK_CODE,
  startBoundariesRun,
} from './support/process-boundaries';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { openBlock, openEditor } from './support/process-editor-screen';
import { processWithEvents } from './support/process-events';
import {
  CANCEL_OPERATION,
  INTERFACE_DECLARATIONS,
  INTERFACE_NAME,
  RECEIVE_OPERATION,
  RESERVE_BY_OPERATION,
  RESERVE_OPERATION,
  STOCK_DECLARATIONS,
  STOCK_INTERFACE_NAME,
  seedInterfacesProcess,
} from './support/process-interfaces';
import {
  CANCEL_MESSAGE,
  MESSAGE_DECLARATIONS,
  ORDER_MESSAGE,
  RECEIVE_ID,
  RECEIVE_STEP,
  REGISTER_STEP,
  startMessagesRun,
} from './support/process-messages';
import { dialog, publish, saveDraft } from './support/process-workspace-screen';
import { returnToTab } from './support/return-to-tab';
import { openRun } from './support/run-boundaries-screen';
import {
  expectCurrentStep,
  openCurrentStep,
  runDiagram,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CALL_ID = 'call';
const CALL_BLOCK = 'Consultar o pedido';
const OPERATION_FIELD = 'Operação do serviço';
/** A borda do erro que a operação da reserva pode dar, com a etapa que o trata. */
const OUT_OF_STOCK: BoundarySample = {
  id: 'out-of-stock',
  name: 'Faltou estoque',
  interrupting: true,
  definition: { type: 'error', errorRef: 'e-stock' },
  leadsTo: 'Comprar o estoque',
};

test.describe('processos: interfaces de serviço no editor', () => {
  test('a pessoa cria a interface com a operação e diz que o processo a oferece', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(MESSAGE_DECLARATIONS));
    await openEditor(page);
    await page.getByRole('button', { name: /^Definições/ }).click();
    const window = dialog(page, 'Definições do processo');
    await window.getByRole('tab', { name: 'Serviços' }).click();
    await window.getByRole('button', { name: 'Nova interface' }).click();
    await window.getByLabel('Nome da interface').fill(INTERFACE_NAME);
    await window
      .getByLabel('O próprio processo oferece esta interface')
      .check();
    await window.getByRole('button', { name: 'Nova operação' }).click();
    await window.getByLabel('Nome da operação').fill(RECEIVE_OPERATION.name);
    await window
      .getByLabel('Mensagem de entrada')
      .selectOption({ label: ORDER_MESSAGE });
    await window
      .getByLabel('Mensagem de resposta (opcional)')
      .selectOption({ label: CANCEL_MESSAGE });
    await window.getByRole('button', { name: 'Fechar', exact: true }).click();
    await saveDraft(page);

    const declarations = () =>
      JSON.parse(processes.draftText(MAIN_PROCESS_ID)).declarations;
    await expect
      .poll(() => declarations().interfaces)
      .toEqual([
        {
          id: expect.any(String),
          name: INTERFACE_NAME,
          operations: [
            {
              id: expect.any(String),
              name: RECEIVE_OPERATION.name,
              inMessageRef: 'm-order',
              outMessageRef: 'm-cancel',
              errorRefs: [],
            },
          ],
        },
      ]);
    const { interfaces, supportedInterfaceRefs } = declarations();
    expect(supportedInterfaceRefs).toEqual([interfaces[0].id]);
  });

  test('a operação escolhida no bloco vai para a versão publicada', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithEvents(INTERFACE_DECLARATIONS, [
        {
          id: CALL_ID,
          type: 'automated-task',
          position: { x: 320, y: 200 },
          data: { label: CALL_BLOCK, activityType: 'http.request.v1' },
        },
      ]),
    );
    const panel = await openBlock({ page, label: CALL_BLOCK });
    await panel
      .getByRole('combobox', { name: OPERATION_FIELD })
      .selectOption({ label: CANCEL_OPERATION.name });
    await saveDraft(page);
    await publish(page, 1);

    const [version] = processes.get(MAIN_PROCESS_ID).versions;
    const published = JSON.stringify(version?.document);
    expect(published).toContain(`"operationRef":"${CANCEL_OPERATION.id}"`);
    expect(published).toContain(`"id":"${CALL_ID}"`);
    expect(published).toContain(`"label":"${CALL_BLOCK}"`);
  });
});

test.describe('processos: operação do serviço na versão publicada', () => {
  test.beforeEach(async ({ board, page, processes, runs }) => {
    seedInterfacesProcess({ board, processes });
    const runId = startMessagesRun({ runs, at: RECEIVE_ID });
    await page.goto(`/processos/execucao?run=${runId}`);
  });

  test('o painel do bloco diz a operação que a pessoa escolheu', async ({
    page,
  }) => {
    const panel = await openCurrentStep({ page, step: RECEIVE_STEP });

    await expect(
      panel.getByRole('region', { name: OPERATION_FIELD }),
    ).toContainText(
      `"${RECEIVE_OPERATION.name}", de "${INTERFACE_NAME}" (escolhida no desenho)`,
    );
  });

  test('o painel do bloco sem escolha diz a operação da atividade dele', async ({
    page,
  }) => {
    await runDiagram(page)
      .getByRole('group', { name: `: ${REGISTER_STEP}` })
      .click();
    const panel = page.getByRole('complementary', { name: REGISTER_STEP });

    await expect(
      panel.getByRole('region', { name: OPERATION_FIELD }),
    ).toContainText(
      '"http.request.v1", de "Atividades do catálogo" (sem escolha no desenho)',
    );
  });
});

test.describe('processos: operação do serviço que falha', () => {
  test('a execução segue pela borda do erro da operação até a etapa que o trata', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startBoundariesRun(
      { board, processes, runs },
      {
        activity: RESERVE_BY_OPERATION,
        boundaries: [OUT_OF_STOCK],
        declarations: STOCK_DECLARATIONS,
        stops: [
          [{ step: RESERVE.id, wait: { kind: 'activity' } }],
          [pathOf(OUT_OF_STOCK)],
        ],
      },
    );
    await openRun(page, runId);
    const panel = await openCurrentStep({ page, step: RESERVE_STEP });
    await expect(
      panel.getByRole('region', { name: OPERATION_FIELD }),
    ).toContainText(
      `"${RESERVE_OPERATION.name}", de "${STOCK_INTERFACE_NAME}" (escolhida no desenho)`,
    );

    runs.boundaries.throwFailure({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: RESERVE_STEP }),
      errorCode: STOCK_CODE,
    });
    await returnToTab(page);

    await expectCurrentStep({ page, step: OUT_OF_STOCK.leadsTo });
  });
});
