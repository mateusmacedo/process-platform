import { expect, type Locator, type Page } from '@playwright/test';

import { OTHER_PERSON } from './support/board-service/baseline';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { openEditor } from './support/process-editor-screen';
import { dialog, saveDraft } from './support/process-workspace-screen';
import { memberSession, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

function definitionsButton(page: Page): Locator {
  return page.getByRole('button', { name: /^Definições/ });
}

async function openDefinitions(page: Page): Promise<Locator> {
  await definitionsButton(page).click();
  const window = dialog(page, 'Definições do processo');
  await expect(window).toBeVisible();
  return window;
}

test.describe('editor de processos: definições', () => {
  test('cria a estrutura e o erro, e o rascunho guarda as declarações', async ({
    page,
    processes,
  }) => {
    await openEditor(page);
    const window = await openDefinitions(page);

    await window.getByRole('button', { name: 'Novo item de dados' }).click();
    await window.getByRole('button', { name: 'Adicionar campo' }).click();
    const field = window.getByRole('listitem', { name: /^Campo / });
    await field.getByLabel('Título').fill('Motivo');
    await window.getByRole('tab', { name: 'Erros' }).click();
    await window.getByRole('button', { name: 'Novo erro' }).click();
    await window.getByLabel('Nome', { exact: true }).fill('Pedido recusado');
    await window.getByLabel('Código', { exact: true }).fill('PED_RECUSADO');
    await window.getByLabel('Dados que o erro leva').selectOption({ index: 1 });
    await window.getByRole('button', { name: 'Fechar' }).click();
    await saveDraft(page);

    await expect
      .poll(() => processes.draftText(MAIN_PROCESS_ID))
      .toContain('PED_RECUSADO');
    const saved = JSON.parse(processes.draftText(MAIN_PROCESS_ID));
    expect(saved.declarations.typeLanguage).toBe(
      'https://json-schema.org/draft/2020-12/schema',
    );
    expect(saved.declarations.errors).toEqual([
      expect.objectContaining({
        name: 'Pedido recusado',
        errorCode: 'PED_RECUSADO',
        structureRef: saved.declarations.itemDefinitions[0].id,
      }),
    ]);
  });

  test('quem só lê o processo vê as definições sem poder mudar', async ({
    page,
    signIn,
  }) => {
    await signIn(
      memberSession({
        person: OTHER_PERSON,
        permissions: ['processes:read'],
      }),
    );
    await openEditor(page);
    const window = await openDefinitions(page);

    await expect(
      window.getByRole('button', { name: 'Novo item de dados' }),
    ).toHaveCount(0);
    await window.getByRole('tab', { name: 'Erros' }).click();
    await expect(window.getByRole('button', { name: 'Novo erro' })).toHaveCount(
      0,
    );
  });
});
