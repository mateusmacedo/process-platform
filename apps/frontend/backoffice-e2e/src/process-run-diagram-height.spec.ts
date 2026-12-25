import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import { boxOf } from './support/box';
import { openCardProcess } from './support/card-process-screen';
import {
  EXAMPLE_PROCESS,
  MAIN_PROCESS_ID,
  PURCHASE_PROCESS,
  purchaseProcess,
} from './support/process-documents';
import { textOf } from './support/process-element-shapes';
import { completePurchaseRequest } from './support/purchase-flow';
import {
  contentOverflow,
  everyBlockIsInside,
  expectBlockToOpenItsPanel,
  runBlocks,
} from './support/run-diagram-height';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const PURCHASE_ID = 'process-purchase';

interface SampleProcess {
  readonly id: string;
  readonly name: string;
  readonly blockCount: number;
}

/** NOTE: o "Pedido de compra" é o desenho alto, de dez linhas de blocos depois de "Organizar". */
const SAMPLES: readonly SampleProcess[] = [
  { id: MAIN_PROCESS_ID, name: EXAMPLE_PROCESS, blockCount: 3 },
  { id: PURCHASE_ID, name: PURCHASE_PROCESS, blockCount: 13 },
];

/** A altura mínima do diagrama, 24rem, sem as bordas do canvas e com folga de arredondamento. */
const DIAGRAM_MIN_HEIGHT = 380;

/** O diagrama inteiro à vista, com folga para a fração de pixel em que a rolagem para. */
const FULLY_VISIBLE = 0.99;

/**
 * Folga entre o fim do diagrama e o rodapé: a linha do tempo e os dados do processo, recolhidos, e o espaçamento do
 * cartão e da página.
 */
const DIAGRAM_FOOTER_MAX_GAP = 136;

const ROUNDING_TOLERANCE = 1;

test.describe('processos: diagrama da execução em janela baixa', () => {
  test.use({ viewport: { width: 1280, height: 720 } });

  for (const sample of SAMPLES) {
    test(`"${sample.name}": a página rola, e cada bloco fica à vista e pode ser clicado`, async ({
      page,
      board,
      processes,
      runs,
    }) => {
      processes.seed(purchaseProcess());
      seedBinding({
        board,
        binding: { triggerColumnId: 'done', processId: sample.id },
      });
      const runId = runs.startOnCard({
        cardId: CARD_ID,
        bindingKey: sample.id,
      });
      await page.goto(`/processos/execucao?run=${runId}`);
      await expect(
        page.getByRole('heading', { level: 2, name: sample.name }),
      ).toBeVisible();
      await expect(runBlocks(page)).toHaveCount(sample.blockCount);
      const diagram = runDiagram(page);

      await page.getByRole('button', { name: 'Organizar' }).click();
      await diagram.scrollIntoViewIfNeeded();

      await expect(diagram).toBeInViewport({ ratio: FULLY_VISIBLE });
      const { height } = await boxOf(diagram);
      expect(height).toBeGreaterThanOrEqual(DIAGRAM_MIN_HEIGHT);
      expect(await contentOverflow(page)).toBeGreaterThan(0);
      await expect.poll(() => everyBlockIsInside(page)).toBe(true);
      for (const block of await runBlocks(page).all()) {
        await expectBlockToOpenItsPanel({ page, block: textOf(block) });
      }
    });
  }
});

test.describe('processos: diagrama da execução em janela alta', () => {
  test.use({ viewport: { width: 1600, height: 1000 } });

  test('com dados do processo na tela, o diagrama vai até o fim da página, sem rolagem', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completePurchaseRequest({ page, section });

    await section
      .getByRole('link', { name: 'Ver diagrama da execução' })
      .click();

    await expectCurrentStep({ page, step: 'Aprovar a compra' });
    await expect(
      page.getByRole('button', { name: /^Dados do processo/ }),
    ).toBeInViewport();
    await expect
      .poll(() => contentOverflow(page))
      .toBeLessThanOrEqual(ROUNDING_TOLERANCE);
    const diagram = await boxOf(runDiagram(page));
    const footer = await boxOf(page.getByRole('contentinfo'));
    const gapToFooter = footer.y - (diagram.y + diagram.height);
    expect(gapToFooter).toBeGreaterThanOrEqual(0);
    expect(gapToFooter).toBeLessThanOrEqual(DIAGRAM_FOOTER_MAX_GAP);
  });
});
