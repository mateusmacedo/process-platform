import { expect, type Locator, type Page } from '@playwright/test';

import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  nodes,
  openEditor,
  properties,
  selectNode,
  toolbar,
} from './support/process-editor-screen';
import {
  EVENT_STEP,
  openStepSimulation,
  processWithEvents,
} from './support/process-events';
import {
  MESSAGE_DECLARATIONS,
  ORDER_MESSAGE,
} from './support/process-messages';
import type { ProcessWorld } from './support/process-service/world';
import { dialog, saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const SEND_BLOCK = 'Enviar o pedido';
const RECEIVE_BLOCK = 'Receber o retorno';
const THROW_BLOCK = 'Avisar o pedido';
const WAIT_BLOCK = 'Esperar o pedido';
const TOKEN = 'token-task-1';

interface BlockSeed {
  readonly id: string;
  readonly type: string;
  readonly label: string;
}

/** Semeia o processo da base com as mensagens declaradas e um bloco solto ao lado dos dele. */
function seedBlock(processes: ProcessWorld, { id, type, label }: BlockSeed) {
  processes.seed(
    processWithEvents(MESSAGE_DECLARATIONS, [
      { id, type, position: { x: 320, y: 200 }, data: { label } },
    ]),
  );
}

interface SavedNode {
  readonly id: string;
  readonly data: Readonly<Record<string, unknown>>;
}

/** Os dados do bloco como o rascunho gravado os tem. */
function savedData(processes: ProcessWorld, id: string) {
  const draft = JSON.parse(processes.draftText(MAIN_PROCESS_ID));
  const saved: readonly SavedNode[] = draft.graph.nodes;
  return saved.find((node) => node.id === id)?.data;
}

/**
 * Abre o editor, enquadra o desenho inteiro e seleciona o bloco, com as propriedades dele à direita.
 *
 * WHY: a vista com que o editor abre pode deixar o bloco fora da área visível, e o clique não pode depender dela.
 */
async function openBlock(page: Page, label: string): Promise<Locator> {
  await openEditor(page);
  await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
  await expect(nodes(page).filter({ hasText: label })).toBeInViewport({
    ratio: 1,
  });
  await selectNode(page, label);
  return properties(page);
}

function messageChoice(page: Page): Locator {
  return properties(page).getByRole('combobox', {
    name: 'Mensagem',
    exact: true,
  });
}

test.describe('processos: mensagens no editor', () => {
  test('a mensagem criada nas definições leva a estrutura escolhida', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithEvents({
        itemDefinitions: MESSAGE_DECLARATIONS.itemDefinitions,
      }),
    );
    await openEditor(page);
    await page.getByRole('button', { name: /^Definições/ }).click();
    const window = dialog(page, 'Definições do processo');
    await window.getByRole('tab', { name: 'Mensagens' }).click();
    await window.getByRole('button', { name: 'Nova mensagem' }).click();
    await window.getByLabel('Nome', { exact: true }).fill(ORDER_MESSAGE);
    await window
      .getByLabel('Dados que a mensagem leva')
      .selectOption({ label: 'pedido' });
    await window.getByRole('button', { name: 'Fechar' }).click();
    await saveDraft(page);

    await expect
      .poll(
        () =>
          JSON.parse(processes.draftText(MAIN_PROCESS_ID)).declarations
            .messages,
      )
      .toEqual([
        { id: expect.any(String), name: ORDER_MESSAGE, itemRef: 'pedido' },
      ]);
  });

  test('o bloco de envio leva a mensagem no lugar da atividade, com uma expressão por campo', async ({
    page,
    processes,
  }) => {
    seedBlock(processes, {
      id: 'send',
      type: 'send-message',
      label: SEND_BLOCK,
    });
    const panel = await openBlock(page, SEND_BLOCK);
    await expect(panel.getByLabel('Atividade', { exact: true })).toBeVisible();

    await messageChoice(page).selectOption({ label: ORDER_MESSAGE });
    await expect(panel.getByLabel('Atividade', { exact: true })).toHaveCount(0);
    await panel.getByLabel('Número (obrigatório)').fill('7');
    await saveDraft(page);

    await expect
      .poll(() => savedData(processes, 'send'))
      .toMatchObject({
        messageRef: 'm-order',
        inputMappings: [{ key: 'numero', expression: '7' }],
      });
  });

  test('a biblioteca insere o "Receber mensagem", que guarda a mensagem e a chave dos dados', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(MESSAGE_DECLARATIONS));
    await openEditor(page);
    await page
      .getByRole('button', { name: 'Inserir Receber mensagem' })
      .click();
    await expect(
      nodes(page)
        .filter({ hasText: 'Receber mensagem' })
        .locator('.process-symbol--task.process-symbol--marker-receive'),
    ).toBeVisible();

    await messageChoice(page).selectOption({ label: ORDER_MESSAGE });
    await properties(page)
      .getByLabel('Chave dos dados recebidos (opcional)')
      .fill('pedido');
    await saveDraft(page);

    await expect
      .poll(() => processes.draftText(MAIN_PROCESS_ID))
      .toMatch(/"type":"receive-task".*"messageRef":"m-order"/);
    expect(processes.draftText(MAIN_PROCESS_ID)).toContain(
      '"outputKey":"pedido"',
    );
  });

  test('o Lançar evento envia a mensagem com os dados dela', async ({
    page,
    processes,
  }) => {
    seedBlock(processes, {
      id: 'throw',
      type: 'throw-event',
      label: THROW_BLOCK,
    });
    const panel = await openBlock(page, THROW_BLOCK);
    await panel.getByRole('button', { name: 'Adicionar mensagem' }).click();
    await panel
      .getByRole('combobox', { name: 'Mensagem 1' })
      .selectOption({ label: ORDER_MESSAGE });
    await panel.getByLabel('Número (obrigatório)').fill('7');
    await saveDraft(page);

    await expect
      .poll(() => savedData(processes, 'throw'))
      .toMatchObject({
        eventDefinitions: [{ type: 'message', messageRef: 'm-order' }],
        eventInputs: [{ mappings: [{ key: 'numero', expression: '7' }] }],
      });
  });

  test('a espera por evento recebe a mensagem e sugere a chave dos dados', async ({
    page,
    processes,
  }) => {
    seedBlock(processes, { id: 'wait', type: 'wait-event', label: WAIT_BLOCK });
    const panel = await openBlock(page, WAIT_BLOCK);
    await panel.getByRole('button', { name: 'Adicionar mensagem' }).click();
    await panel
      .getByRole('combobox', { name: 'Mensagem 1' })
      .selectOption({ label: ORDER_MESSAGE });
    await saveDraft(page);

    await expect
      .poll(() => savedData(processes, 'wait'))
      .toMatchObject({
        eventDefinitions: [{ type: 'message', messageRef: 'm-order' }],
        eventOutputs: [{ key: 'pedido_recebido' }],
      });
  });

  test('o problema da mensagem que falta aparece no campo dela', async ({
    page,
    processes,
  }) => {
    const problem = `${RECEIVE_BLOCK}: escolha a mensagem que a tarefa espera.`;
    seedBlock(processes, {
      id: 'receive',
      type: 'receive-task',
      label: RECEIVE_BLOCK,
    });
    processes.answerValidation(() => ({
      issues: [
        {
          key: 'missing-message-reference:receive',
          code: 'missing-message-reference',
          severity: 'error',
          message: problem,
          nodeId: 'receive',
          field: 'messageRef',
        },
      ],
      levels: [],
    }));
    await openBlock(page, RECEIVE_BLOCK);

    await expect(messageChoice(page)).toHaveAttribute('aria-invalid', 'true');
    await expect(messageChoice(page)).toHaveAccessibleDescription(problem);
  });
});

test.describe('processos: mensagens na simulação', () => {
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
        type: 'message-caught',
        token: TOKEN,
        exception: 'boundary',
        exceptionName: 'Pedido',
        messageName: ORDER_MESSAGE,
        interrupting: true,
        cancelledActivities: [TOKEN],
      },
    ],
  });

  async function simulate(page: Page): Promise<Locator> {
    await openEditor(page);
    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await simulation.getByText('Mensagem recebida').click();
    await expect(simulation.getByLabel('Nome da mensagem')).toHaveValue(
      ORDER_MESSAGE,
    );
    return simulation;
  }

  test('a pessoa entrega a mensagem com os dados, e a trilha avisa o efeito da atividade cancelada', async ({
    page,
    processes,
  }) => {
    const answers: unknown[] = [];
    processes.seed(processWithEvents(MESSAGE_DECLARATIONS));
    processes.answerSimulation((request) => {
      answers.push(request.answers);
      return OPENED(request);
    });
    const simulation = await simulate(page);

    await simulation.getByLabel('Número (obrigatório)').fill('7');
    await simulation.getByRole('button', { name: 'Informar mensagem' }).click();

    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(
      `${EVENT_STEP.name}: mensagem ${ORDER_MESSAGE} capturada, pela borda Pedido. A atividade em curso foi cancelada, e o efeito dela pode ter ocorrido.`,
    );
    expect(answers.at(-1)).toEqual([
      {
        type: 'message-received',
        step: EVENT_STEP.step,
        token: TOKEN,
        message: ORDER_MESSAGE,
        values: { numero: 7 },
      },
    ]);
  });

  test('a simulação aponta os valores que não servem à estrutura', async ({
    page,
    processes,
  }) => {
    const problem = `${EVENT_STEP.name}: a mensagem ${ORDER_MESSAGE} chegou com valores que não são do tipo dos campos: numero.`;
    processes.seed(processWithEvents(MESSAGE_DECLARATIONS));
    processes.answerSimulation((request) => {
      const answered = Array.isArray(request.answers) && request.answers.length;
      return {
        ...OPENED(request),
        issues: answered
          ? [
              {
                code: 'payload-not-captured',
                step: EVENT_STEP.step,
                nodeId: EVENT_STEP.step,
                answer: null,
                message: problem,
              },
            ]
          : [],
      };
    });
    const simulation = await simulate(page);

    await simulation.getByRole('button', { name: 'Informar mensagem' }).click();

    await expect(
      simulation.getByRole('list', { name: 'Problemas da simulação' }),
    ).toHaveText(problem);
  });
});

test.describe('integrações: mensagens', () => {
  test('a entrada que publica mensagem não pede quadro e não leva alvo ao serviço', async ({
    page,
    integration,
  }) => {
    await page.goto('/administracao/integracoes');
    await page.getByRole('tab', { name: 'Entradas' }).click();
    await page.getByRole('button', { name: 'Nova integração' }).click();
    const window = dialog(page, 'Nova integração de entrada');
    await window.getByLabel('Nome').fill('Pedidos');
    await window.getByLabel('Tipo').selectOption({ label: 'Publica mensagem' });
    await expect(window.getByLabel('Quadro')).toHaveCount(0);
    await window.getByRole('button', { name: 'Criar integração' }).click();

    await expect(
      page.getByRole('region', { name: 'Credencial de "Pedidos"' }),
    ).toContainText('"messageName"');
    expect(integration.inbound.all()[0]).toMatchObject({
      kind: 'PUBLISH_MESSAGE',
      target: null,
    });
  });

  test('o webhook assina a mensagem enviada com o nome do contrato', async ({
    page,
    integration,
  }) => {
    await page.goto('/administracao/integracoes');
    await page.getByRole('button', { name: 'Novo webhook' }).first().click();
    const window = dialog(page, 'Novo webhook');
    await window.getByLabel('Nome').fill('Pedidos');
    await window
      .getByLabel('URL de destino')
      .fill('https://pedidos.exemplo.com/hook');
    await window.getByLabel('Mensagem enviada por um processo').check();
    await window.getByRole('button', { name: 'Criar webhook' }).click();

    await expect
      .poll(() => integration.all()[0]?.events)
      .toEqual(['message.sent.v1']);
  });
});
