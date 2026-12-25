import { expect, type Locator, type Page } from '@playwright/test';

import type { CorrelationKeyRecord } from './support/execution/records';
import {
  CORRELATION_DECLARATIONS,
  NUMBER_PROPERTY,
  NUMBER_PROPERTY_ID,
  ORDER_KEY,
  ORDER_KEY_ID,
} from './support/process-correlation';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { openEditor, toolbar } from './support/process-editor-screen';
import {
  EVENT_STEP,
  openStepSimulation,
  processWithEvents,
} from './support/process-events';
import {
  CHECK_STEP,
  MESSAGE_DECLARATIONS,
  ORDER_MESSAGE,
  RECEIVE_ID,
  RECEIVE_STEP,
  seedMessagesProcess,
  startMessagesRun,
} from './support/process-messages';
import type { ProcessWorld } from './support/process-service/world';
import { dialog, saveDraft } from './support/process-workspace-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const TOKEN = 'token-task-1';

/** As definições como o rascunho gravado as tem. */
function savedDeclarations(processes: ProcessWorld) {
  return JSON.parse(processes.draftText(MAIN_PROCESS_ID)).declarations;
}

const correlationKeys = (page: Page) =>
  page.getByRole('region', { name: 'Chaves de correlação' });

test.describe('processos: correlação nas definições', () => {
  async function openDefinitions(page: Page, tab: string): Promise<Locator> {
    await openEditor(page);
    await page.getByRole('button', { name: /^Definições/ }).click();
    const window = dialog(page, 'Definições do processo');
    await window.getByRole('tab', { name: tab }).click();
    return window;
  }

  test('a propriedade tirada da mensagem e a chave que ela forma vão para o rascunho', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(MESSAGE_DECLARATIONS));
    const window = await openDefinitions(page, 'Correlação');

    await window.getByRole('button', { name: 'Nova propriedade' }).click();
    const property = window.getByRole('region', {
      name: /^Propriedade de correlação /,
    });
    await property.getByLabel('Nome', { exact: true }).fill(NUMBER_PROPERTY);
    await property
      .getByLabel('Tipo', { exact: true })
      .selectOption({ label: 'Número' });
    await property.getByRole('button', { name: 'Adicionar mensagem' }).click();
    await property
      .getByLabel('Campo da mensagem')
      .selectOption({ label: 'Número' });
    await window.getByRole('button', { name: 'Nova chave' }).click();
    const key = window.getByRole('region', { name: /^Chave de correlação / });
    await key.getByLabel('Nome', { exact: true }).fill(ORDER_KEY);
    await key.getByRole('checkbox', { name: NUMBER_PROPERTY }).check();
    await window.getByRole('button', { name: 'Fechar' }).click();
    await saveDraft(page);

    await expect
      .poll(() => savedDeclarations(processes))
      .toMatchObject({
        correlationProperties: [
          {
            name: NUMBER_PROPERTY,
            type: 'number',
            retrievalExpressions: [
              { messageRef: 'm-order', messagePath: 'mensagem.numero' },
            ],
          },
        ],
        correlationKeys: [{ name: ORDER_KEY }],
      });
    const saved = savedDeclarations(processes);
    expect(saved.correlationKeys[0].correlationPropertyRefs).toEqual([
      saved.correlationProperties[0].id,
    ]);
  });

  test('o prazo de retenção da mensagem vai para o rascunho em ISO 8601', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(MESSAGE_DECLARATIONS));
    const window = await openDefinitions(page, 'Mensagens');
    const message = window.getByRole('region', {
      name: `Mensagem ${ORDER_MESSAGE}`,
    });

    await message
      .getByRole('checkbox', {
        name: 'Guardar a mensagem que chega antes da espera',
      })
      .check();
    await message
      .getByLabel('Unidade de prazo de retenção')
      .selectOption({ label: 'dias' });
    await message.getByLabel('Prazo de retenção', { exact: true }).fill('2');
    await window.getByRole('button', { name: 'Fechar' }).click();
    await saveDraft(page);

    await expect
      .poll(() => savedDeclarations(processes).messages[0].retention)
      .toBe('P2D');
  });

  test('o problema da expressão aparece no campo dela', async ({
    page,
    processes,
  }) => {
    const problem = `A expressão que tira "${NUMBER_PROPERTY}" da mensagem "${ORDER_MESSAGE}" lê o campo "cliente", que não é do tipo da propriedade.`;
    const itemId = `${NUMBER_PROPERTY_ID}.m-order`;
    processes.seed(processWithEvents(CORRELATION_DECLARATIONS));
    processes.answerValidation(() => ({
      issues: [
        {
          key: `correlation-type-mismatch:${itemId}`,
          code: 'correlation-type-mismatch',
          severity: 'error',
          message: problem,
          itemId,
        },
      ],
      levels: [],
    }));

    const window = await openDefinitions(page, 'Correlação');

    await expect(
      window.getByLabel('Expressão', { exact: true }),
    ).toHaveAccessibleDescription(problem);
  });
});

test.describe('processos: correlação na simulação', () => {
  const OPENED = openStepSimulation({
    kind: 'automated-task',
    opened: [
      {
        type: 'message-wait-opened',
        step: EVENT_STEP.step,
        token: TOKEN,
        exception: 'boundary',
        messageName: ORDER_MESSAGE,
      },
    ],
    answered: [
      {
        ...EVENT_STEP,
        type: 'correlation-updated',
        messageName: ORDER_MESSAGE,
        key: ORDER_KEY_ID,
        keyName: ORDER_KEY,
        origin: 'received',
      },
    ],
  });

  const wasAnswered = (answers: unknown) =>
    Array.isArray(answers) && answers.length > 0;

  /** Entrega a mensagem com o número pela etapa aberta. */
  async function deliver(page: Page): Promise<Locator> {
    await openEditor(page);
    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await simulation.getByText('Mensagem recebida').click();
    await simulation.getByLabel('Número (obrigatório)').fill('7');
    await simulation.getByRole('button', { name: 'Informar mensagem' }).click();
    return simulation;
  }

  test('a mensagem entregue preenche a chave, e a tela mostra o valor dela', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(CORRELATION_DECLARATIONS));
    processes.answerSimulation((request) => ({
      ...OPENED(request),
      correlations: wasAnswered(request.answers)
        ? [
            {
              key: ORDER_KEY_ID,
              step: null,
              values: { [NUMBER_PROPERTY_ID]: 7 },
              failed: [],
            },
          ]
        : [],
    }));

    const simulation = await deliver(page);

    await expect(
      simulation
        .getByRole('region', { name: 'Chaves de correlação' })
        .getByRole('listitem', { name: `Chave ${ORDER_KEY}` }),
    ).toContainText(`${NUMBER_PROPERTY}7`);
  });

  test('a mensagem de outra execução é recusada com o motivo do serviço', async ({
    page,
    processes,
  }) => {
    const refusal = `Esta mensagem é de outra execução: o valor não é o mesmo em ${ORDER_KEY}.`;
    processes.seed(processWithEvents(CORRELATION_DECLARATIONS));
    processes.answerSimulation((request) => ({
      ...OPENED({ document: request.document }),
      issues: wasAnswered(request.answers)
        ? [
            {
              code: 'correlation-mismatch',
              step: EVENT_STEP.step,
              nodeId: EVENT_STEP.step,
              answer: 0,
              message: refusal,
            },
          ]
        : [],
    }));

    const simulation = await deliver(page);

    await expect(simulation.getByRole('alert')).toHaveText(refusal);
  });
});

test.describe('processos: correlação na execução', () => {
  const FILLED: CorrelationKeyRecord = {
    key: ORDER_KEY_ID,
    values: { [NUMBER_PROPERTY_ID]: 7 },
    missing: [],
  };

  test.beforeEach(({ board, processes }) => {
    seedMessagesProcess({
      board,
      processes,
      declarations: CORRELATION_DECLARATIONS,
    });
  });

  interface RegisterParams {
    readonly page: Page;
    readonly number: string;
  }

  /** Registra a mensagem do pedido na etapa que a espera, com a execução já aberta. */
  async function registerOrder({ page, number }: RegisterParams) {
    const panel = await openCurrentStep({ page, step: RECEIVE_STEP });
    await panel
      .getByRole('button', { name: `Registrar mensagem ${ORDER_MESSAGE}` })
      .click();
    const window = dialog(page, 'Registrar mensagem');
    await window.getByLabel('Número (obrigatório)').fill(number);
    await window.getByRole('button', { name: 'Registrar mensagem' }).click();
  }

  test('a mensagem registrada preenche a chave que estava sem valor', async ({
    page,
    runs,
  }) => {
    const runId = startMessagesRun({ runs, at: RECEIVE_ID });
    await page.goto(`/processos/execucao?run=${runId}`);
    await expect(correlationKeys(page)).toContainText('Ainda sem valor');

    await registerOrder({ page, number: '7' });

    await expectCurrentStep({ page, step: CHECK_STEP });
    await expect(correlationKeys(page)).toContainText(`${NUMBER_PROPERTY}7`);
  });

  test('a mensagem com outro valor na chave é recusada, e a linha do tempo diz por quê', async ({
    page,
    runs,
  }) => {
    const runId = startMessagesRun({ runs, at: RECEIVE_ID });
    runs.correlate({ runId, keys: [FILLED] });
    await page.goto(`/processos/execucao?run=${runId}`);

    await registerOrder({ page, number: '8' });
    await page.getByText('Linha do tempo', { exact: true }).click();

    await expect(page.getByRole('main')).toContainText(
      `Mensagem "${ORDER_MESSAGE}" recusada: ela é de outra execução, porque leva outro valor numa chave de correlação`,
    );
  });

  test('a chave que não pôde ser calculada diz que só chega a mensagem endereçada', async ({
    page,
    runs,
  }) => {
    const runId = startMessagesRun({ runs, at: RECEIVE_ID });
    runs.correlate({
      runId,
      keys: [{ key: ORDER_KEY_ID, values: {}, missing: [NUMBER_PROPERTY] }],
    });

    await page.goto(`/processos/execucao?run=${runId}`);

    await expect(correlationKeys(page)).toContainText(
      `Sem valor: não foi possível calcular ${NUMBER_PROPERTY}. A execução só recebe a mensagem endereçada a ela: registre-a na etapa que a espera.`,
    );
  });
});
