import { expect, type Page } from '@playwright/test';

/**
 * Abre o menu do usuário no cabeçalho e segue por um dos itens dele.
 *
 * WHY: o HTML chega antes da hidratação e um clique nesse intervalo se perde, então repete até o menu abrir; a checagem
 * do item impede que uma repetição feche o menu que o clique anterior já abriu.
 */
export async function openUserMenuItem(page: Page, item: string) {
  const named = { name: item, exact: true };
  const entry = page
    .getByRole('link', named)
    .or(page.getByRole('button', named));
  await expect(async () => {
    if (!(await entry.isVisible())) {
      await page
        .getByRole('button', { name: 'Abrir o menu do usuário' })
        .click();
    }
    await expect(entry).toBeVisible({ timeout: 1000 });
  }).toPass();
  await entry.click();
}
