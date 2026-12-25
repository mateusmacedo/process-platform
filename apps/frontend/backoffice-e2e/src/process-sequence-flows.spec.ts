import { expect, type Locator } from '@playwright/test';

import { seedBinding } from './support/board-setup';
import { clickEdge } from './support/flow-geometry';
import {
  connect,
  type DraftParams,
  draftDocument,
  endNode,
  processWithDraft,
  startNode,
} from './support/process-drafts';
import {
  canvas,
  edge,
  openEditor,
  properties,
  selectNode,
} from './support/process-editor-screen';
import { publish, saveDraft } from './support/process-workspace-screen';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-flows';
const PROCESS_NAME = 'Compra com desvio';
const EDITOR_ADDRESS = `/processos?processo=${PROCESS_ID}`;
const CARD_ID = 'item-4';
const CHECK_ID = 'check';
const CHECK_STEP = 'Conferir pedido';
const SPLIT = 'Valor alto?';
const FLOW_NAME = 'Pedido recebido';
const ENTRY_FLOW = `Conexão de Início para ${CHECK_STEP}`;
const YES_FLOW = `Conexão de ${SPLIT} para Pedir cotação, Sim`;
const NO_FLOW = `Conexão de ${SPLIT} para Pagar, Não`;
const BY_DEFAULT = 'caminho padrão';

/** Início > Conferir pedido > Valor alto? (Sim: Pedir cotação; Não, o caminho padrão: Pagar) > Fim. */
const PURCHASE: DraftParams = {
  nodes: [
    startNode({ x: 240, y: 0 }),
    {
      id: CHECK_ID,
      type: 'human-task',
      position: { x: 200, y: 120 },
      data: { label: CHECK_STEP, role: 'Compras' },
    },
    {
      id: 'high',
      type: 'decision',
      position: { x: 200, y: 300 },
      data: {
        label: SPLIT,
        defaultBranchId: 'no',
        branches: [
          { id: 'yes', label: 'Sim', condition: 'valor acima do limite' },
          { id: 'no', label: 'Não' },
        ],
      },
    },
    {
      id: 'quote',
      type: 'task',
      position: { x: 0, y: 480 },
      data: { label: 'Pedir cotação' },
    },
    {
      id: 'pay',
      type: 'task',
      position: { x: 400, y: 480 },
      data: { label: 'Pagar' },
    },
    endNode({ x: 240, y: 660 }),
  ],
  edges: [
    connect({ source: 'start', target: CHECK_ID }),
    connect({ source: CHECK_ID, target: 'high' }),
    connect({ source: 'high', target: 'quote', sourceHandle: 'yes' }),
    connect({ source: 'high', target: 'pay', sourceHandle: 'no' }),
    connect({ source: 'quote', target: 'end' }),
    connect({ source: 'pay', target: 'end' }),
  ],
};

/** A barra do caminho padrão no começo da conexão. */
function defaultMark(flow: Locator): Locator {
  return flow.locator('.process-flow-mark--default');
}

/** Qualquer sinal no começo da conexão: a barra ou o losango. */
function anyMark(flow: Locator): Locator {
  return flow.locator('.process-flow-mark');
}

test.describe('processos: ligações', () => {
  test('o nome dado a uma ligação continua ao reabrir o editor e aparece no diagrama da execução', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(
      processWithDraft({ id: PROCESS_ID, name: PROCESS_NAME, draft: PURCHASE }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: SPLIT });

    await clickEdge({ page, edge: edge(page, ENTRY_FLOW) });
    await properties(page).getByLabel('Rótulo').fill(FLOW_NAME);
    await saveDraft(page);
    await page.reload();

    await expect(edge(page, `${ENTRY_FLOW}, ${FLOW_NAME}`)).toHaveCount(1);
    await expect(
      canvas(page).getByText(FLOW_NAME, { exact: true }),
    ).toBeVisible();

    await selectNode(page, 'Pagar');
    await properties(page)
      .getByLabel('Título', { exact: true })
      .fill('Pagar o fornecedor');
    await saveDraft(page);
    await expect
      .poll(() => processes.draftText(PROCESS_ID))
      .toContain(FLOW_NAME);

    await publish(page, 1);
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PROCESS_ID },
    });
    runs.script({ processId: PROCESS_ID, stops: [[CHECK_ID]] });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: PROCESS_ID,
    });
    await page.goto(`/processos/execucao?run=${runId}`);

    await expectCurrentStep({ page, step: CHECK_STEP });
    await expect(
      runDiagram(page).getByText(FLOW_NAME, { exact: true }),
    ).toBeVisible();
    await expect(
      runDiagram(page).getByRole('group', {
        name: `${ENTRY_FLOW}, ${FLOW_NAME}`,
      }),
    ).toHaveCount(1);
  });

  test('a barra fica na ligação do caminho padrão, muda com ele e some sem ele', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({ id: PROCESS_ID, name: PROCESS_NAME, draft: PURCHASE }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: SPLIT });

    await expect(
      defaultMark(edge(page, `${NO_FLOW}, ${BY_DEFAULT}`)),
    ).toHaveCount(1);
    await expect(edge(page, YES_FLOW)).toHaveCount(1);
    await expect(anyMark(edge(page, YES_FLOW))).toHaveCount(0);

    await selectNode(page, SPLIT);
    const defaultPath = properties(page).getByLabel('Caminho padrão', {
      exact: true,
    });
    await defaultPath.selectOption({ label: 'Sim' });

    await expect(
      defaultMark(edge(page, `${YES_FLOW}, ${BY_DEFAULT}`)),
    ).toHaveCount(1);
    await expect(edge(page, NO_FLOW)).toHaveCount(1);
    await expect(anyMark(edge(page, NO_FLOW))).toHaveCount(0);

    await defaultPath.selectOption({ label: 'Nenhum' });

    await expect(edge(page, YES_FLOW)).toHaveCount(1);
    await expect(anyMark(canvas(page))).toHaveCount(0);
  });

  test('o seletor de bloco explica a barra do caminho padrão', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({ id: PROCESS_ID, name: PROCESS_NAME, draft: PURCHASE }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: SPLIT });

    await page
      .getByLabel(`Inserir bloco na conexão de Início para ${CHECK_STEP}`)
      .click();

    const legend = page
      .getByRole('dialog', { name: 'Inserir bloco na conexão' })
      .getByRole('list', { name: 'Legenda das conexões' });
    await expect(legend).toContainText('Caminho padrão');
    await expect(defaultMark(legend)).toHaveCount(1);
  });

  test('o diagrama da execução mostra a barra do caminho padrão da versão e a explica na legenda', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const document = draftDocument(PURCHASE);
    processes.seed({
      id: PROCESS_ID,
      name: PROCESS_NAME,
      draft: document,
      versions: [{ document }],
    });
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PROCESS_ID },
    });
    runs.script({ processId: PROCESS_ID, stops: [[CHECK_ID]] });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: PROCESS_ID,
    });

    await page.goto(`/processos/execucao?run=${runId}`);

    await expectCurrentStep({ page, step: CHECK_STEP });
    const diagram = runDiagram(page);
    await expect(
      defaultMark(
        diagram.getByRole('group', { name: `${NO_FLOW}, ${BY_DEFAULT}` }),
      ),
    ).toHaveCount(1);
    const conditional = diagram.getByRole('group', { name: YES_FLOW });
    await expect(conditional).toHaveCount(1);
    await expect(anyMark(conditional)).toHaveCount(0);
    const legend = page.getByRole('list', { name: 'Legenda do diagrama' });
    await expect(legend).toContainText('Caminho padrão');
    await expect(defaultMark(legend)).toHaveCount(1);
  });
});
