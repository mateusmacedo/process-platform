import { expect, type Page } from '@playwright/test';

import {
  CORRELATION_DECLARATIONS,
  NUMBER_PROPERTY,
  NUMBER_PROPERTY_ID,
  ORDER_KEY,
  ORDER_KEY_ID,
} from './support/process-correlation';
import {
  CHARGE_STEP,
  CONTEXT_DECLARATIONS,
  completeOrder,
  FINISH_STEP,
  NUMBER_PATH,
  SEPARATE_STEP,
  seedContextProcess,
  startContextRun,
} from './support/process-correlation-context';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  openBlock,
  openEditor,
  toolbar,
} from './support/process-editor-screen';
import {
  openStepSimulation,
  processWithEvents,
} from './support/process-events';
import { ORDER_MESSAGE } from './support/process-messages';
import { dialog, publish } from './support/process-workspace-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CALCULATED = 'Calculada pelos dados do processo: muda quando eles mudam.';

/** A chave "Pedido" na seção das chaves de correlação da execução. */
const orderKey = (page: Page) =>
  page
    .getByRole('region', { name: 'Chaves de correlação' })
    .getByRole('listitem', { name: `Chave ${ORDER_KEY}` });

const openRun = (page: Page, runId: string) =>
  page.goto(`/processos/execucao?run=${runId}`);

test.describe('processos: correlação por contexto no editor', () => {
  async function openCorrelation(page: Page) {
    await openEditor(page);
    await page.getByRole('button', { name: /^Definições/ }).click();
    const window = dialog(page, 'Definições do processo');
    await window.getByRole('tab', { name: 'Correlação' }).click();
    return window;
  }

  test('a assinatura criada na aba Correlação vai para a versão publicada', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(CORRELATION_DECLARATIONS));
    const window = await openCorrelation(page);

    await window.getByRole('button', { name: 'Nova assinatura' }).click();
    await window
      .getByRole('region', { name: `Assinatura da chave ${ORDER_KEY}` })
      .getByLabel(`Expressão de ${NUMBER_PROPERTY}`)
      .fill(NUMBER_PATH);
    await window.getByRole('button', { name: 'Fechar' }).click();
    await publish(page, 1);

    const published = processes.find(MAIN_PROCESS_ID)?.versions[0]?.document;
    expect(published).toMatchObject({
      declarations: {
        correlationSubscriptions: [
          {
            correlationKeyRef: ORDER_KEY_ID,
            bindings: [
              {
                correlationPropertyRef: NUMBER_PROPERTY_ID,
                dataPath: NUMBER_PATH,
              },
            ],
          },
        ],
      },
    });
  });

  test('o problema do vínculo aparece no campo dele', async ({
    page,
    processes,
  }) => {
    const problem = `O vínculo da propriedade "${NUMBER_PROPERTY}" na assinatura da chave "${ORDER_KEY}" está sem expressão.`;
    const itemId = `subscription-order.${NUMBER_PROPERTY_ID}`;
    processes.seed(processWithEvents(CONTEXT_DECLARATIONS));
    processes.answerValidation(() => ({
      issues: [
        {
          key: `correlation-binding-blank:${itemId}`,
          code: 'correlation-binding-blank',
          severity: 'error',
          message: problem,
          itemId,
        },
      ],
      levels: [],
    }));

    const window = await openCorrelation(page);

    await expect(
      window.getByLabel(`Expressão de ${NUMBER_PROPERTY}`),
    ).toHaveAccessibleDescription(problem);
  });

  test('a tarefa que recebe a mensagem diz que a espera é por predicado', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithEvents(CONTEXT_DECLARATIONS, [
        {
          id: 'receive',
          type: 'receive-task',
          position: { x: 320, y: 200 },
          data: { label: CHARGE_STEP, messageRef: 'm-order' },
        },
      ]),
    );

    const panel = await openBlock({ page, label: CHARGE_STEP });

    await expect(panel).toContainText(
      `Esta espera é por predicado: os dados do processo calculam a chave "${ORDER_KEY}", e a mesma mensagem chega a todas as esperas que casarem.`,
    );
  });

  test('a simulação diz que os dados do processo mudaram a chave', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(CONTEXT_DECLARATIONS));
    processes.answerSimulation(
      openStepSimulation({
        kind: 'automated-task',
        opened: [
          {
            type: 'correlation-updated',
            step: null,
            name: null,
            messageName: null,
            key: ORDER_KEY_ID,
            keyName: ORDER_KEY,
            origin: 'context',
          },
        ],
        answered: [],
      }),
    );
    await openEditor(page);

    await toolbar(page).getByRole('button', { name: 'Simular' }).click();

    await expect(
      page.getByRole('dialog', { name: 'Simular o processo' }),
    ).toContainText(
      `Os dados do processo mudaram a chave de correlação ${ORDER_KEY} (${NUMBER_PROPERTY}).`,
    );
  });
});

test.describe('processos: correlação por contexto na execução', () => {
  test.beforeEach(({ board, processes }) => {
    seedContextProcess({ board, processes });
  });

  test('a chave aparece desde o início, com o dado que ainda falta', async ({
    page,
    runs,
  }) => {
    await openRun(page, startContextRun({ runs }));

    await expect(orderKey(page)).toContainText(
      `Ainda sem valor: o processo não tem um dado que sirva para ${NUMBER_PROPERTY} (${NUMBER_PATH}).`,
    );
  });

  test('o dado do processo dá o valor à chave', async ({ page, runs }) => {
    await openRun(page, startContextRun({ runs, numbers: [7] }));

    await expect(orderKey(page)).toContainText(
      `${CALCULATED}${NUMBER_PROPERTY}7`,
    );
  });

  test('a chave acompanha a correção do dado', async ({ page, runs }) => {
    await openRun(page, startContextRun({ runs, numbers: [0] }));
    await expect(orderKey(page)).toContainText(`${NUMBER_PROPERTY}0`);

    completeOrder({ runs, number: 7 });
    await page.reload();

    await expect(orderKey(page)).toContainText(`${NUMBER_PROPERTY}7`);
  });

  test('a etapa que espera mostra a quem mais a mensagem chega', async ({
    page,
    runs,
  }) => {
    await openRun(page, startContextRun({ runs, numbers: [7] }));

    const panel = await openCurrentStep({ page, step: CHARGE_STEP });

    await expect(panel.getByRole('region', { name: 'Mensagem' })).toContainText(
      `Pelos dados do processo, a mesma mensagem chega também a: ${SEPARATE_STEP}.`,
    );
  });

  test('a mesma mensagem chega às duas esperas, e a execução segue', async ({
    page,
    runs,
  }) => {
    await openRun(page, startContextRun({ runs, numbers: [7] }));
    await expectCurrentStep({ page, step: CHARGE_STEP });
    await expectCurrentStep({ page, step: SEPARATE_STEP });

    runs.publishMessage({ messageName: ORDER_MESSAGE, values: { numero: 7 } });
    await page.reload();

    await expectCurrentStep({ page, step: FINISH_STEP });
  });
});
