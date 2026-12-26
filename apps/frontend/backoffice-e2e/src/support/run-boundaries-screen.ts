import type { Locator, Page } from '@playwright/test';

/** Abre a página da execução, com o diagrama e a linha do tempo. */
export async function openRun(page: Page, runId: string): Promise<void> {
  await page.goto(`/processos/execucao?run=${runId}`);
}

/** Os eventos de borda ativos no painel de um bloco do diagrama. */
export function armedBoundaries(panel: Locator): Locator {
  return panel.getByRole('region', { name: 'Eventos de borda ativos' });
}

/** Abre a linha do tempo da página da execução e devolve o conteúdo da página, em que o teste lê os fatos. */
export async function openRunTimeline(page: Page): Promise<Locator> {
  await page.getByText('Linha do tempo', { exact: true }).click();
  return page.getByRole('main');
}
