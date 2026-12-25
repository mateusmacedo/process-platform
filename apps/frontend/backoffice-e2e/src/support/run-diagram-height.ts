import { expect, type Locator, type Page } from '@playwright/test';

import { boxOf } from './box';
import { runDiagram } from './run-diagram-screen';

/** O que o teste usa da área de conteúdo; o tsconfig do e2e não carrega os tipos do DOM. */
interface ScrollArea {
  readonly scrollHeight: number;
  readonly clientHeight: number;
}

/** Quantos pixels a área de conteúdo tem para rolar; zero quando a página cabe na janela. */
export async function contentOverflow(page: Page): Promise<number> {
  return page
    .getByRole('main')
    .evaluate((area: ScrollArea) => area.scrollHeight - area.clientHeight);
}

/** Os blocos do nível aberto no diagrama da execução. */
export function runBlocks(page: Page): Locator {
  return runDiagram(page).locator('.react-flow__node');
}

/** Se todos os blocos cabem inteiros, ao mesmo tempo, dentro da área visível do diagrama. */
export async function everyBlockIsInside(page: Page): Promise<boolean> {
  const area = await boxOf(runDiagram(page));
  const right = area.x + area.width;
  const bottom = area.y + area.height;
  for (const block of await runBlocks(page).all()) {
    const box = await boxOf(block);
    const fitsAcross = box.x >= area.x && box.x + box.width <= right;
    const fitsDown = box.y >= area.y && box.y + box.height <= bottom;
    if (!fitsAcross || !fitsDown) {
      return false;
    }
  }
  return true;
}

export interface RunBlockParams {
  readonly page: Page;
  readonly block: Locator;
}

/**
 * Clica no bloco e confere que o painel aberto é o dele.
 *
 * WHY: o clique vai perto do canto de cima, porque no meio do subprocesso pode estar o botão que abre o nível dele; e o
 * painel fecha no fim, porque as conexões do bloco selecionado sobem e poderiam ficar na frente do bloco seguinte.
 */
export async function expectBlockToOpenItsPanel({
  page,
  block,
}: RunBlockParams): Promise<void> {
  const label = await block.locator('.process-block__label').textContent();
  const name = (label ?? '').trim();
  const { width, height } = await boxOf(block);
  await block.click({ position: { x: width / 4, y: height / 4 } });

  const panel = page.getByRole('complementary', { name, exact: true });
  await expect(panel).toBeVisible();
  await panel
    .getByRole('button', { name: 'Fechar os detalhes do bloco' })
    .click();
  await expect(panel).toHaveCount(0);
}
