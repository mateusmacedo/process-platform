import type { Locator, Page } from '@playwright/test';

import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const TALL_PROCESS_ID = 'process-tall';
const TALL_PROCESS = 'Pedido em duas folhas';
export const REVIEW_ID = 'review';
export const REVIEW_STEP = 'Revisar o pedido';
const APPROVE_STEP = 'Aprovar o pedido';
/** A ligação que passa da primeira para a segunda folha. */
export const CUT_FLOW = `conexão de ${REVIEW_STEP} para ${APPROVE_STEP}`;
/** O subprocesso que ainda não tem desenho. */
export const BLANK_SUBPROCESS = 'Cobrança';

const NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: REVIEW_ID,
    type: 'task',
    position: { x: 0, y: 120 },
    data: { label: REVIEW_STEP },
  },
  {
    id: 'billing',
    type: 'subprocess',
    position: { x: 320, y: 120 },
    data: { label: BLANK_SUBPROCESS, process: { nodes: [], edges: [] } },
  },
  {
    id: 'approve',
    type: 'task',
    position: { x: 0, y: 1300 },
    data: { label: APPROVE_STEP },
  },
  endNode({ x: 40, y: 1480 }),
];

/**
 * Início > "Revisar o pedido" > "Aprovar o pedido" > Fim, com a aprovação longe da revisão: em A4, de pé e sem encolher,
 * o desenho ocupa duas folhas. Publicado na versão 1.
 */
export function tallProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: NODES,
    edges: [
      connect({ source: 'start', target: REVIEW_ID }),
      connect({ source: REVIEW_ID, target: 'approve' }),
      connect({ source: 'approve', target: 'end' }),
    ],
  });
  return {
    id: TALL_PROCESS_ID,
    name: TALL_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}

/** A janela em que se escolhem o papel e os níveis. */
export function printDialog(page: Page): Locator {
  return page.getByRole('dialog', { name: 'Imprimir o diagrama' });
}

/** A folha à mostra na prévia, pelo nome dela ("Folha 1 de 2, Processo principal"). */
export function previewSheet(page: Page, name: string): Locator {
  return printDialog(page).getByRole('region', { name, exact: true });
}

/** As folhas que vão para o papel, fora da tela até a impressão. */
export function printedSheets(page: Page): Locator {
  return page.locator('.process-print > .process-print-page');
}

/**
 * Troca a janela de impressão do navegador por uma contagem. Chame antes do `goto`.
 *
 * WHY: a janela de impressão é do navegador, e não da página; o teste não consegue fechá-la. O código vai como texto
 * porque o `tsconfig` do e2e não tem a lib DOM.
 */
export async function countPrints(page: Page): Promise<void> {
  await page.addInitScript({
    content:
      'window.printCount = 0; window.print = () => { window.printCount += 1; };',
  });
}

/** Quantas vezes a página mandou imprimir. */
export function printCount(page: Page): Promise<unknown> {
  return page.evaluate('window.printCount');
}

/** A pessoa fecha a janela de impressão do navegador. */
export async function finishPrinting(page: Page): Promise<void> {
  await page.evaluate("window.dispatchEvent(new Event('afterprint'))");
}
