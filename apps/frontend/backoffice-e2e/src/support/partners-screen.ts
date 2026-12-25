import { expect, type Locator, type Page } from '@playwright/test';

export const PARTNERS_ADDRESS = '/administracao/parceiros';

const EDITION_COLUMN = /Editar/;

export async function openPartners(page: Page) {
  await page.goto(PARTNERS_ADDRESS);
  await expect(
    page.getByRole('heading', { level: 1, name: 'Parceiros' }),
  ).toBeVisible();
}

export interface PartnerRow {
  readonly name: string;
  readonly type: string;
  readonly description: string;
}

/** Confere as linhas da lista, na ordem: nome, tipo, descrição e as ações de cada parceiro. */
export async function expectPartnerRows(
  page: Page,
  partners: readonly PartnerRow[],
) {
  const cells = page
    .getByRole('table', { name: 'Parceiros do espaço' })
    .getByRole('cell');
  await expect(cells).toHaveText(
    partners.flatMap(({ name, type, description }) => [
      name,
      type,
      description,
      EDITION_COLUMN,
    ]),
  );
}

/** Escolhe no filtro da lista um tipo, ou "Todos os tipos", pelo nome da opção. */
export async function filterByType(page: Page, option: string) {
  await page
    .getByLabel('Filtrar por tipo', { exact: true })
    .selectOption({ label: option });
}

export async function openPartnerCreation(page: Page): Promise<Locator> {
  await page.getByRole('button', { name: 'Novo parceiro' }).click();
  return page.getByRole('dialog', { name: 'Novo parceiro' });
}

/** Abre a janela de edição do parceiro de nome dado. */
export async function openPartnerEdition(
  page: Page,
  name: string,
): Promise<Locator> {
  await page.getByRole('button', { name: `Editar o parceiro ${name}` }).click();
  return page.getByRole('dialog', { name: 'Editar parceiro' });
}

export interface NewPartner {
  /** O tipo como a tela o chama: "Empresa" ou "Papel". */
  readonly type: string;
  readonly name: string;
  readonly description?: string;
}

/** Cria o parceiro pela janela e espera o aviso de que ele foi criado. */
export async function createPartner(page: Page, partner: NewPartner) {
  const dialog = await openPartnerCreation(page);
  await dialog
    .getByLabel('Tipo', { exact: true })
    .selectOption({ label: partner.type });
  await dialog.getByLabel('Nome', { exact: true }).fill(partner.name);
  await dialog
    .getByLabel('Descrição', { exact: true })
    .fill(partner.description ?? '');
  await dialog.getByRole('button', { name: 'Criar parceiro' }).click();
  await expect(
    page.getByText(`Parceiro "${partner.name}" criado.`),
  ).toBeVisible();
}
