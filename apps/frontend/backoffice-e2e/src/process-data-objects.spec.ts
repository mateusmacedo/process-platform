import { expect, type Locator, type Page } from '@playwright/test';

import { dragBetween } from './flow-drag';
import { seedBinding } from './support/board-setup';
import { clickEdge } from './support/flow-geometry';
import {
  connect,
  type DraftNode,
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
  port,
  properties,
} from './support/process-editor-screen';
import { nodeIn } from './support/process-element-shapes';
import { saveDraft } from './support/process-workspace-screen';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-data';
const PROCESS_NAME = 'Compra documentada';
const EDITOR_ADDRESS = `/processos?processo=${PROCESS_ID}`;
const CARD_ID = 'item-4';
const CHECK_ID = 'check';
const CHECK = 'Conferir pedido';
const PAY = 'Pagar';
const ORDER_ID = 'order';
const ORDER = 'Pedido';
const WRITTEN = `Dado ${ORDER}, gravado por ${CHECK}`;
const READ = `Dado ${ORDER}, lido por ${PAY}`;
const DOTTED = '.process-edge--data';

/** Início > Conferir pedido > Pagar > Fim. */
const PURCHASE: DraftParams = {
  nodes: [
    startNode({ x: 240, y: 0 }),
    {
      id: CHECK_ID,
      type: 'human-task',
      position: { x: 200, y: 140 },
      data: { label: CHECK, role: 'Compras' },
    },
    {
      id: 'pay',
      type: 'task',
      position: { x: 200, y: 340 },
      data: { label: PAY },
    },
    endNode({ x: 240, y: 540 }),
  ],
  edges: [
    connect({ source: 'start', target: CHECK_ID }),
    connect({ source: CHECK_ID, target: 'pay' }),
    connect({ source: 'pay', target: 'end' }),
  ],
};

const ORDER_OBJECT: DraftNode = {
  id: ORDER_ID,
  type: 'data-object',
  position: { x: 560, y: 260 },
  data: { label: ORDER },
};

/** O mesmo processo com o Pedido, que a conferência grava e o pagamento lê. */
const DOCUMENTED: DraftParams = {
  nodes: [...PURCHASE.nodes, ORDER_OBJECT],
  edges: [
    ...(PURCHASE.edges ?? []),
    connect({ source: CHECK_ID, target: ORDER_ID }),
    connect({ source: ORDER_ID, target: 'pay' }),
  ],
};

function linkedSteps(page: Page, name: string): Locator {
  return properties(page).getByRole('group', { name });
}

interface DrawnLink {
  readonly source: string;
  readonly target: string;
}

function savedLinks(text: string): string[] {
  const { graph } = JSON.parse(text) as {
    readonly graph: { readonly edges: DrawnLink[] };
  };
  return graph.edges.map(({ source, target }) => `${source} > ${target}`);
}

test.describe('editor de processos: objeto de dados', () => {
  test('liga o objeto a quem grava e a quem lê pelo mouse, e o rascunho guarda as duas', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({
        id: PROCESS_ID,
        name: PROCESS_NAME,
        draft: { ...PURCHASE, nodes: [...PURCHASE.nodes, ORDER_OBJECT] },
      }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: PAY });

    await dragBetween({
      page,
      from: port(page, `Saída de ${CHECK}`),
      to: port(page, `Ponto de gravação de ${ORDER}`),
    });
    await expect(edge(page, WRITTEN)).toHaveCount(1);
    await dragBetween({
      page,
      from: port(page, `Ponto de leitura de ${ORDER}`),
      to: port(page, `Entrada de ${PAY}`),
    });
    await expect(edge(page, READ)).toHaveCount(1);
    await expect(canvas(page).locator(DOTTED)).toHaveCount(2);

    await saveDraft(page);
    await expect
      .poll(() => savedLinks(processes.draftText(PROCESS_ID)))
      .toEqual(
        expect.arrayContaining([
          `${CHECK_ID} > ${ORDER_ID}`,
          `${ORDER_ID} > pay`,
        ]),
      );
  });

  test('liga, desliga e marca como lista pelo painel, sem o mouse no canvas', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({
        id: PROCESS_ID,
        name: PROCESS_NAME,
        draft: DOCUMENTED,
      }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: PAY });
    await nodeIn(canvas(page), ORDER_ID).click();

    const readers = linkedSteps(page, 'Etapas que leem');
    await expect(readers.getByRole('listitem')).toHaveText([PAY]);
    await readers.getByRole('combobox').selectOption({ label: CHECK });
    await expect(edge(page, `Dado ${ORDER}, lido por ${CHECK}`)).toHaveCount(1);
    await readers.getByRole('button', { name: `Desligar ${PAY}` }).click();
    await expect(edge(page, READ)).toHaveCount(0);

    await properties(page).getByLabel('É uma lista').check();
    await expect(
      canvas(page).locator('.process-marker--multi-instance'),
    ).toHaveCount(1);
  });

  test('o painel da ligação diz o objeto e quem o lê, sem transição para configurar', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({
        id: PROCESS_ID,
        name: PROCESS_NAME,
        draft: DOCUMENTED,
      }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: PAY });

    await clickEdge({ page, edge: edge(page, READ) });

    await expect(properties(page)).toContainText('Lido por');
    await expect(properties(page).getByLabel('Rótulo')).toHaveCount(0);
  });

  test('a execução mostra o objeto sem passar por ele e explica a linha na legenda', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const document = draftDocument(DOCUMENTED);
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

    await expectCurrentStep({ page, step: CHECK });
    const diagram = runDiagram(page);
    await expect(diagram.locator(DOTTED)).toHaveCount(2);
    await expect(
      page.getByRole('list', { name: 'Legenda do diagrama' }),
    ).toContainText('a execução não passa por ela');

    await diagram.getByText(ORDER, { exact: true }).click();

    await expect(
      page.getByText(
        'A execução não passa por este bloco: ele só documenta o processo.',
      ),
    ).toBeVisible();
    await expect(page.getByRole('region', { name: 'Lido por' })).toContainText(
      PAY,
    );
  });
});
