import type { Page } from '@playwright/test';

/**
 * WHY: o `tsconfig` do e2e não tem a lib DOM, então o código que roda no navegador vai como texto, como em
 * `process-editor.spec.ts`.
 */
const LEAVE_AND_COME_BACK =
  "['blur', 'focus'].forEach((name) => window.dispatchEvent(new Event(name)))";

/**
 * A pessoa sai da aba e volta: as telas da execução leem de novo ao voltar (`useReloadOnFocus`). É como o teste mostra o
 * que o motor simulado fez sozinho, como o ponto seguro da pausa ou o vencimento do temporizador.
 */
export async function returnToTab(page: Page): Promise<void> {
  await page.evaluate(LEAVE_AND_COME_BACK);
}
