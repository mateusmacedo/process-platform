import { expect, type Locator, type Page } from '@playwright/test';

import { seedBinding } from './support/board-setup';
import {
  type BorderPlace,
  clickEdge,
  endOfEdge,
  type FlowEnd,
  isInsideCanvas,
} from './support/flow-geometry';
import {
  connect,
  type DraftParams,
  endNode,
  processWithDraft,
  startNode,
} from './support/process-drafts';
import {
  edge,
  nodes,
  openEditor,
  port,
  properties,
  toolbar,
} from './support/process-editor-screen';
import {
  outlineOnCanvas,
  outlineOnScreen,
} from './support/process-element-shapes';
import type { ProcessWorld } from './support/process-service/world';
import { publish, saveDraft } from './support/process-workspace-screen';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-anchors';
const PROCESS_NAME = 'Compra da esquerda para a direita';
const EDITOR_ADDRESS = `/processos?processo=${PROCESS_ID}`;
const CARD_ID = 'item-4';
const START = 'Início';
const CHECK_ID = 'check';
const CHECK = 'Conferir pedido';
const SPLIT = 'Valor alto?';
const PAY = 'Pagar';
const END = 'Fim';
const ENTRY_FLOW = `Conexão de ${START} para ${CHECK}`;
const SPLIT_FLOW = `Conexão de ${CHECK} para ${SPLIT}`;
const NO_FLOW = `Conexão de ${SPLIT} para ${PAY}, Não`;

/** Movimentos do mouse até o lugar em que a ponta é solta. */
const DRAG_STEPS = 10;
/** Folga, em pixels do canvas, entre o lugar pedido e o gravado: o mouse e a posição são arredondados. */
const TOLERANCE = 5;

const RIGHT_MIDDLE: BorderPlace = { side: 'right', at: 0.5 };
const LEFT_MIDDLE: BorderPlace = { side: 'left', at: 0.5 };
/** Fora dos vértices do losango: o meio do lado de cima à esquerda dele. */
const UPPER_LEFT_SIDE: BorderPlace = { side: 'top', at: 0.25 };
/** O meio do lado de cima à direita do losango; o de baixo é onde o ponto do ramo "Não" já fica. */
const UPPER_RIGHT_SIDE: BorderPlace = { side: 'right', at: 0.25 };

/** Início, Conferir pedido e Valor alto? lado a lado; Início e Conferir pedido ainda sem conexão. */
const PURCHASE: DraftParams = {
  nodes: [
    startNode({ x: 0, y: 96 }),
    {
      id: CHECK_ID,
      type: 'human-task',
      position: { x: 320, y: 96 },
      data: { label: CHECK, role: 'Compras' },
    },
    {
      id: 'high',
      type: 'decision',
      position: { x: 640, y: 96 },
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
      position: { x: 640, y: 320 },
      data: { label: 'Pedir cotação' },
    },
    {
      id: 'pay',
      type: 'task',
      position: { x: 960, y: 320 },
      data: { label: PAY },
    },
    endNode({ x: 800, y: 512 }),
  ],
  edges: [
    connect({ source: CHECK_ID, target: 'high' }),
    connect({ source: 'high', target: 'quote', sourceHandle: 'yes' }),
    connect({ source: 'high', target: 'pay', sourceHandle: 'no' }),
    connect({ source: 'quote', target: 'end' }),
    connect({ source: 'pay', target: 'end' }),
  ],
};

interface OpenParams {
  readonly page: Page;
  readonly processes: ProcessWorld;
}

async function openPurchase({ page, processes }: OpenParams) {
  processes.seed(
    processWithDraft({ id: PROCESS_ID, name: PROCESS_NAME, draft: PURCHASE }),
  );
  await openEditor(page, { address: EDITOR_ADDRESS, block: SPLIT });
  await frameDrawing(page);
}

function nodeOf(page: Page, text: string): Locator {
  return nodes(page).filter({ hasText: text });
}

/**
 * Enquadra o desenho inteiro e espera ele caber no canvas.
 *
 * WHY: o editor abre aproximado no primeiro bloco, com os da direita fora da área visível, e o mouse não alcança o que
 * está lá: o React Flow desfaz a rolagem que o Playwright usa para mostrar a alça, e o botão aperta fora dela.
 */
async function frameDrawing(page: Page) {
  await expect(nodeOf(page, SPLIT)).toBeVisible();
  await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
  for (const text of [START, PAY, END]) {
    await expect
      .poll(() => isInsideCanvas(page, nodeOf(page, text)))
      .toBe(true);
  }
}

interface DropParams {
  readonly page: Page;
  readonly from: Locator;
  readonly node: Locator;
  readonly place: BorderPlace;
}

// WHY: em passos, porque num salto só o React Flow ainda não registrou o arraste quando o botão é solto.
async function dropOnBorder({ page, from, node, place }: DropParams) {
  await from.hover();
  await page.mouse.down();
  const { x, y } = await outlineOnScreen({ node, place });
  await page.mouse.move(x, y, { steps: DRAG_STEPS });
  await page.mouse.up();
}

/** A alça com que se arrasta uma ponta da conexão. */
function gripOf(flow: Locator, end: FlowEnd): Locator {
  return flow.locator(`.react-flow__edgeupdater-${end}`);
}

interface TouchParams {
  readonly flow: Locator;
  readonly end: FlowEnd;
  readonly node: Locator;
  readonly place: BorderPlace;
}

/** Quanto a ponta da linha está longe do lugar da borda, em pixels do canvas. */
async function gapOf({ flow, end, node, place }: TouchParams): Promise<number> {
  const drawn = await endOfEdge({ edge: flow, end });
  const wanted = await outlineOnCanvas({ node, place });
  return Math.hypot(drawn.x - wanted.x, drawn.y - wanted.y);
}

async function expectTouch(params: TouchParams) {
  await expect.poll(() => gapOf(params)).toBeLessThanOrEqual(TOLERANCE);
}

test.describe('processos: conexão em qualquer ponto da borda', () => {
  test('liga pela esquerda e pela direita, e o lugar volta ao reabrir, na versão publicada e no diagrama da execução', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    await openPurchase({ page, processes });
    const flow = edge(page, ENTRY_FLOW);
    const start = nodeOf(page, START);
    const check = nodeOf(page, CHECK);

    await dropOnBorder({
      page,
      from: port(page, `Saída de ${START}`),
      node: check,
      place: LEFT_MIDDLE,
    });
    await expect(flow).toHaveCount(1);
    await expectTouch({ flow, end: 'target', node: check, place: LEFT_MIDDLE });

    await dropOnBorder({
      page,
      from: gripOf(flow, 'source'),
      node: start,
      place: RIGHT_MIDDLE,
    });
    await expectTouch({
      flow,
      end: 'source',
      node: start,
      place: RIGHT_MIDDLE,
    });

    await saveDraft(page);
    await page.reload();

    await expect(flow).toHaveCount(1);
    await expectTouch({
      flow,
      end: 'source',
      node: start,
      place: RIGHT_MIDDLE,
    });
    await expectTouch({ flow, end: 'target', node: check, place: LEFT_MIDDLE });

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
    await expectCurrentStep({ page, step: CHECK });

    const diagram = runDiagram(page);
    const drawnFlow = diagram.getByRole('group', { name: ENTRY_FLOW });
    const drawnNode = (text: string) =>
      diagram.locator('.react-flow__node').filter({ hasText: text });
    await expectTouch({
      flow: drawnFlow,
      end: 'source',
      node: drawnNode(START),
      place: RIGHT_MIDDLE,
    });
    await expectTouch({
      flow: drawnFlow,
      end: 'target',
      node: drawnNode(CHECK),
      place: LEFT_MIDDLE,
    });
  });

  test('prende as conexões do desvio fora dos vértices, sem trocar o ramo, e a arrumação e o desfazer respeitam o lugar', async ({
    page,
    processes,
  }) => {
    await openPurchase({ page, processes });
    const split = nodeOf(page, SPLIT);
    const entry = edge(page, SPLIT_FLOW);
    const exit = edge(page, `${NO_FLOW}, caminho padrão`);
    const onSplit = {
      entry: {
        flow: entry,
        end: 'target',
        node: split,
        place: UPPER_LEFT_SIDE,
      },
      exit: {
        flow: exit,
        end: 'source',
        node: split,
        place: UPPER_RIGHT_SIDE,
      },
    } as const;

    await dropOnBorder({
      page,
      from: gripOf(entry, 'target'),
      node: split,
      place: UPPER_LEFT_SIDE,
    });
    await expectTouch(onSplit.entry);

    await dropOnBorder({
      page,
      from: gripOf(exit, 'source'),
      node: split,
      place: UPPER_RIGHT_SIDE,
    });
    await expect(exit).toHaveCount(1);
    await expectTouch(onSplit.exit);

    await toolbar(page)
      .getByRole('button', { name: 'Layout automático' })
      .click();
    await expectTouch(onSplit.entry);
    await expectTouch(onSplit.exit);

    const undo = toolbar(page).getByRole('button', { name: 'Desfazer' });
    await undo.click();
    await undo.click();
    await expect.poll(() => gapOf(onSplit.exit)).toBeGreaterThan(TOLERANCE);
    await expectTouch(onSplit.entry);
  });

  test('leva a ponta de chegada para outro lado de um bloco comum, sem trocar a conexão', async ({
    page,
    processes,
  }) => {
    await openPurchase({ page, processes });
    const flow = edge(page, `${NO_FLOW}, caminho padrão`);
    const pay = nodeOf(page, PAY);

    await dropOnBorder({
      page,
      from: gripOf(flow, 'target'),
      node: pay,
      place: LEFT_MIDDLE,
    });

    await expect(flow).toHaveCount(1);
    await expectTouch({ flow, end: 'target', node: pay, place: LEFT_MIDDLE });
  });

  test('escolhe o lado e a posição pelo teclado, nas propriedades da conexão', async ({
    page,
    processes,
  }) => {
    await openPurchase({ page, processes });
    const flow = edge(page, SPLIT_FLOW);
    const check = nodeOf(page, CHECK);
    const sideField = properties(page).getByLabel('Lado da saída');
    const positionField = properties(page).getByLabel('Posição da saída (%)');

    await flow.focus();
    await page.keyboard.press('Enter');
    await expect(sideField).toHaveValue('handle');
    await expect(positionField).toHaveCount(0);

    await sideField.focus();
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('ArrowDown');
    await expect(sideField).toHaveValue('right');
    await expectTouch({
      flow,
      end: 'source',
      node: check,
      place: RIGHT_MIDDLE,
    });

    await page.keyboard.press('Tab');
    await expect(positionField).toBeFocused();
    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.type('25');
    await expectTouch({
      flow,
      end: 'source',
      node: check,
      place: { side: 'right', at: 0.25 },
    });

    await saveDraft(page);
    await page.reload();
    await frameDrawing(page);
    await clickEdge({ page, edge: flow });
    await expect(sideField).toHaveValue('right');
    await expect(positionField).toHaveValue('25');
  });
});
