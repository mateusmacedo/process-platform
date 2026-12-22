import { expect, type Locator, type Page } from '@playwright/test';

export const CONNECTIONS_ADDRESS = '/administracao/conexoes';

export function connectionsTable(page: Page): Locator {
  return page.getByRole('table', { name: 'Conexões do espaço' });
}

/** As células da linha da conexão: nome, tipo, destino, capacidade, chamadas por minuto, domínios, segredo e ações. */
export function rowCells(page: Page, name: string): Locator {
  return connectionsTable(page)
    .getByRole('row')
    .filter({ hasText: name })
    .getByRole('cell');
}

export async function openConnections(page: Page) {
  await page.goto(CONNECTIONS_ADDRESS);
  await expect(
    page.getByRole('heading', { level: 1, name: 'Conexões' }),
  ).toBeVisible();
}

export interface FormFields {
  readonly [label: string]: string;
}

/** Preenche os campos da janela pelo rótulo exato. */
export async function fillForm(dialog: Locator, fields: FormFields) {
  for (const [label, value] of Object.entries(fields)) {
    await dialog.getByLabel(label, { exact: true }).fill(value);
  }
}

export async function openCreation(page: Page): Promise<Locator> {
  await page.getByRole('button', { name: 'Nova conexão' }).first().click();
  return page.getByRole('dialog', { name: 'Nova conexão' });
}

/** Abre a janela de edição da conexão de nome dado. */
export async function openEdition(page: Page, name: string): Promise<Locator> {
  await page.getByRole('button', { name: `Editar a conexão ${name}` }).click();
  return page.getByRole('dialog', { name: 'Editar conexão' });
}
