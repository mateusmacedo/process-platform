import { expect } from '@playwright/test';

import { MAIN_PROCESS_ID } from './support/process-documents';
import { openBlock, openEditor } from './support/process-editor-screen';
import { processWithEvents } from './support/process-events';
import {
  CANCEL_OPERATION,
  INTERFACE_DECLARATIONS,
  INTERFACE_NAME,
  RECEIVE_OPERATION,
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
import { openCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CALL_BLOCK = 'Consultar o pedido';
const OPERATION_FIELD = 'Operação do serviço';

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
          id: 'call',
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

    await expect
      .poll(() =>
        JSON.stringify(processes.find(MAIN_PROCESS_ID)?.versions[0]?.document),
      )
      .toContain(`"operationRef":"${CANCEL_OPERATION.id}"`);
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
