/** A tela que importa o contrato de um serviço para as definições do processo. */
import type { Locator, Page } from '@playwright/test';

import { type OpenEditorOptions, openEditor } from './process-editor-screen';
import type { SampleFile } from './process-service/contract-samples';
import { dialog } from './process-workspace-screen';

export const IMPORT_DIALOG = 'Importar contrato';
export const REFRESH_DIALOG = 'Atualizar contrato';

/** Abre o editor na aba "Serviços" das definições. */
export async function openServices(
  page: Page,
  options: OpenEditorOptions = {},
): Promise<Locator> {
  await openEditor(page, options);
  await page.getByRole('button', { name: /^Definições/ }).click();
  const window = dialog(page, 'Definições do processo');
  await window.getByRole('tab', { name: 'Serviços' }).click();
  return window;
}

/** Abre a importação de um contrato novo, no passo do arquivo. */
export async function openImport(
  page: Page,
  options: OpenEditorOptions = {},
): Promise<Locator> {
  const window = await openServices(page, options);
  await window.getByRole('button', { name: IMPORT_DIALOG }).click();
  return dialog(page, IMPORT_DIALOG);
}

interface ChosenFile {
  readonly window: Locator;
  readonly file: SampleFile;
}

/** Escolhe o arquivo do contrato, o que já o envia. */
export async function chooseContract({ window, file }: ChosenFile) {
  await window.getByLabel('Arquivo do contrato').setInputFiles(file);
}

/** O cartão do contrato importado, na aba "Serviços". */
export function contractCard(window: Locator, name: string): Locator {
  return window.getByRole('region', { name: `Contrato ${name}`, exact: true });
}

/** Fecha as definições, para salvar o rascunho. */
export async function closeDefinitions(window: Locator) {
  await window.getByRole('button', { name: 'Fechar', exact: true }).click();
}
