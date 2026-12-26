import { expect, type Locator, type Page } from '@playwright/test';

import { decisionDialog } from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import {
  FULLY_VISIBLE,
  nodes,
  openEditor,
  properties,
  selectNode,
  toolbar,
} from './support/process-editor-screen';
import type { ProcessWorld } from './support/process-service/world';
import {
  CHECK_STEP,
  FORWARD_ID,
  FORWARD_STEP,
  ORDER_MESSAGE,
  RECEIVE_ID,
  RECEIVE_STEP,
  STRUCTURED_PROCESS_ID,
  startStructuredRun,
  structuredMessagesProcess,
} from './support/process-structured-messages';
import { dialog, publish, saveDraft } from './support/process-workspace-screen';
import { openRun } from './support/run-boundaries-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

/** A chave com que o recebimento guarda os dados do pedido. */
const ORDER_KEY = 'origem';
const CUSTOMER_EXPRESSION =
  "{'nome': etapas.origem.cliente.nome, 'cidade': 'Olinda'}";
const ITEMS_EXPRESSION = 'etapas.origem.itens.filter(i, i.quantidade > 1.0)';

/** Monta no editor o recebimento, que guarda os dados do pedido, e o envio, que leva o cliente remontado e os itens. */
async function assembleMessageTasks(page: Page): Promise<void> {
  await openEditor(page, {
    address: `/processos?processo=${STRUCTURED_PROCESS_ID}`,
    block: RECEIVE_STEP,
  });
  await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
  await expect(nodes(page).filter({ hasText: FORWARD_STEP })).toBeInViewport({
    ratio: FULLY_VISIBLE,
  });
  const panel = properties(page);
  await selectNode(page, RECEIVE_STEP);
  await panel
    .getByLabel('Chave dos dados recebidos (opcional)')
    .fill(ORDER_KEY);
  await selectNode(page, FORWARD_STEP);
  await panel.getByLabel('Cliente', { exact: true }).fill(CUSTOMER_EXPRESSION);
  await panel.getByLabel('Itens', { exact: true }).fill(ITEMS_EXPRESSION);
  await saveDraft(page);
  await publish(page, 1);
}

interface SentField {
  readonly key: string;
  readonly expression: string;
}

interface PublishedData {
  readonly inputMappings?: readonly SentField[];
}

interface PublishedNode {
  readonly id: string;
  readonly data: PublishedData;
}

interface PublishedGraph {
  readonly nodes: readonly PublishedNode[];
}

interface PublishedBlock {
  readonly processes: ProcessWorld;
  readonly id: string;
}

/** O bloco de mesmo id na versão publicada. */
function publishedData({ processes, id }: PublishedBlock): PublishedData {
  const [version] = processes.get(STRUCTURED_PROCESS_ID).versions;
  const graph = version?.document.graph as PublishedGraph;
  const block = graph.nodes.find((node) => node.id === id);
  return block?.data ?? {};
}

/** A expressão de cada campo da mensagem enviada, na versão publicada. */
function sentExpressions(processes: ProcessWorld): Record<string, string> {
  const { inputMappings = [] } = publishedData({ processes, id: FORWARD_ID });
  const expressions: Record<string, string> = {};
  for (const { key, expression } of inputMappings) {
    expressions[key] = expression;
  }
  return expressions;
}

const group = (within: Locator, name: string) =>
  within.getByRole('group', { name, exact: true });

/** Registra o pedido pela tela da execução, com o cliente e dois itens, o segundo sem a quantidade. */
async function registerOrder(page: Page): Promise<void> {
  const step = await openCurrentStep({ page, step: RECEIVE_STEP });
  await step
    .getByRole('button', { name: `Registrar mensagem ${ORDER_MESSAGE}` })
    .click();
  const window = dialog(page, 'Registrar mensagem');
  await window.getByLabel('Número (obrigatório)').fill('7');
  const customer = group(window, 'Cliente');
  await customer.getByLabel('Nome (obrigatório)').fill('Ana');
  await customer.getByLabel('Cidade').fill('Recife');
  const addItem = window.getByRole('button', { name: 'Acrescentar item' });
  await addItem.click();
  const first = group(window, 'Itens, item 1');
  await first.getByLabel('Produto (obrigatório)').fill('Caixa');
  await first.getByLabel('Quantidade').fill('2');
  await addItem.click();
  await group(window, 'Itens, item 2')
    .getByLabel('Produto (obrigatório)')
    .fill('Fita');
  await window.getByRole('button', { name: 'Registrar mensagem' }).click();
  await expect(window).toBeHidden();
}

interface RunReading {
  readonly runs: ProcessRuns;
  readonly runId: string;
}

/** Os valores que a tela levou ao `run` na mensagem registrada. */
function registeredValues({ runs, runId }: RunReading): unknown {
  const requested = runs.world
    .timeline(runId)
    .find((entry) => entry.type === 'run.message-requested.v1');
  return requested?.body.values;
}

test.describe('processos: tarefas de mensagem com objeto e lista de objetos', () => {
  test('o recebimento guarda o pedido, a tarefa seguinte mostra os dados dele e o envio leva o cliente remontado', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(structuredMessagesProcess());
    await assembleMessageTasks(page);
    expect(publishedData({ processes, id: RECEIVE_ID })).toMatchObject({
      label: RECEIVE_STEP,
      outputKey: ORDER_KEY,
    });
    expect(sentExpressions(processes)).toEqual({
      numero: 'etapas.origem.numero',
      cliente: CUSTOMER_EXPRESSION,
      itens: ITEMS_EXPRESSION,
    });

    const runId = startStructuredRun({ board, runs });
    await openRun(page, runId);
    await registerOrder(page);
    await expectCurrentStep({ page, step: CHECK_STEP });
    expect(registeredValues({ runs, runId })).toEqual({
      numero: 7,
      cliente: { nome: 'Ana', cidade: 'Recife' },
      itens: [{ produto: 'Caixa', quantidade: 2 }, { produto: 'Fita' }],
    });

    await page.goto('/processos/tarefas');
    await page.getByRole('button', { name: `Decidir: ${CHECK_STEP}` }).click();
    const decision = decisionDialog({ page, stepName: CHECK_STEP });
    const data = decision.getByRole('region', { name: 'Dados do processo' });
    for (const text of ['Cliente: Nome', 'Ana', 'Cliente: Cidade', 'Recife']) {
      await expect(data.getByText(text, { exact: true })).toBeVisible();
    }
    await expect(data).toContainText('Linha 1: Produto: Caixa, Quantidade: 2');
    await expect(data).toContainText('Linha 2: Produto: Fita');

    await decision.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect.poll(() => runs.world.run(runId).lifecycle).toBe('closed');
  });
});
