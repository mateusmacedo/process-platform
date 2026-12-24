import { expect, type Locator, type Page } from '@playwright/test';

/** O diagrama da página da execução do processo. */
export function runDiagram(page: Page): Locator {
  return page.getByLabel('Diagrama da execução');
}

export interface CurrentStepParams {
  readonly page: Page;
  /** O nome do bloco que precisa estar marcado como a etapa atual. */
  readonly step: string;
}

/** Seleciona o bloco da etapa atual no diagrama e devolve o painel com os detalhes dele. */
export async function openCurrentStep({
  page,
  step,
}: CurrentStepParams): Promise<Locator> {
  await runDiagram(page)
    .getByLabel(new RegExp(`${step}.*, etapa atual$`))
    .click();
  return page.getByRole('complementary', { name: step });
}

/** Espera o diagrama marcar o bloco como a etapa atual. */
export async function expectCurrentStep({
  page,
  step,
}: CurrentStepParams): Promise<void> {
  await expect(
    runDiagram(page).getByLabel(new RegExp(`${step}.*, etapa atual$`)),
  ).toBeVisible();
}
