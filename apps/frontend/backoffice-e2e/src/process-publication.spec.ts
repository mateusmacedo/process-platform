import { expect, type Page } from '@playwright/test';

import { bindingsField, openBoardSettings } from './support/binding-screen';
import { openBoard } from './support/board-screen';
import {
  openCardProcess,
  runStep,
  startLinkedProcess,
} from './support/card-process-screen';
import {
  EXAMPLE_PROCESS,
  MAIN_PROCESS_ID,
  unpublishedInitialProcess,
} from './support/process-documents';
import {
  canvas,
  draftStatus,
  openEditor,
  properties,
  selectNode,
} from './support/process-editor-screen';
import { missingConnections } from './support/process-service/validation-answers';
import {
  dialog,
  publish,
  publishButton,
  SAVED_ON_SERVER,
  saveDraft,
  versionsButton,
} from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const RENAMED_STEP = 'Conferir pedido';

/** O selo da situação do processo aberto, ao lado do seletor. */
function statusBadge(page: Page, text: string) {
  return page.getByRole('main').getByText(text, { exact: true });
}

/** Renomeia a "Primeira etapa" pelo painel: a mudança que a versão 2 publica. */
async function renameFirstStep(page: Page) {
  await selectNode(page, 'Primeira etapa');
  await properties(page)
    .getByLabel('Título', { exact: true })
    .fill(RENAMED_STEP);
  await expect(canvas(page).getByText(RENAMED_STEP)).toBeVisible();
}

test.describe('editor de processos: publicação e versões', () => {
  test('publica a versão 1 de um processo que só tem rascunho', async ({
    page,
    processes,
  }) => {
    processes.seed(unpublishedInitialProcess());
    await openEditor(page);
    await expect(statusBadge(page, 'Rascunho')).toBeVisible();
    await expect(versionsButton(page)).toHaveText('Versões (0)');
    await expect(versionsButton(page)).toBeDisabled();

    await publish(page, 1);

    await expect(statusBadge(page, 'Publicada v1')).toBeVisible();
    await expect(versionsButton(page)).toHaveText('Versões (1)');
    await expect(draftStatus(page)).toHaveText(SAVED_ON_SERVER);
    await expect(publishButton(page)).toBeDisabled();
    await expect(publishButton(page)).toHaveAccessibleDescription(
      'Não há alterações desde a versão 1.',
    );
    await expect
      .poll(() => processes.versionNumbers(MAIN_PROCESS_ID))
      .toEqual([1]);
  });

  test('recusa publicar com erros no desenho e explica o motivo', async ({
    page,
    processes,
  }) => {
    processes.answerValidation(missingConnections);
    await openEditor(page);

    await page.getByRole('button', { name: 'Inserir Etapa' }).click();

    await expect(publishButton(page)).toBeDisabled();
    await expect(publishButton(page)).toHaveAccessibleDescription(
      'Corrija os 2 erros do processo para publicar.',
    );
    await page.getByRole('button', { name: 'Desfazer' }).click();
    await expect(publishButton(page)).toHaveAccessibleDescription(
      'Não há alterações desde a versão 1.',
    );
    expect(await processes.versionNumbers(MAIN_PROCESS_ID)).toEqual([1]);
  });

  test('publica a versão 2 depois de mudar o rascunho e lista as versões', async ({
    page,
    processes,
  }) => {
    await openEditor(page);
    await renameFirstStep(page);
    await saveDraft(page);
    await expect(
      statusBadge(page, 'Publicada v1, com alterações não publicadas'),
    ).toBeVisible();

    await publish(page, 2);

    await expect(statusBadge(page, 'Publicada v2')).toBeVisible();
    await expect
      .poll(() => processes.versionNumbers(MAIN_PROCESS_ID))
      .toEqual([1, 2]);
    await versionsButton(page).click();
    const versions = dialog(page, `Versões de ${EXAMPLE_PROCESS}`);
    await expect(versions.getByRole('listitem')).toHaveText([
      /^Versão 2 publicada em /,
      /^Versão 1 publicada em /,
    ]);

    await versions
      .getByRole('button', { name: 'Abrir a versão 1 como rascunho' })
      .click();
    await dialog(page, 'Abrir a versão 1 como rascunho')
      .getByRole('button', { name: 'Substituir o rascunho' })
      .click();
    await expect(canvas(page).getByText('Primeira etapa')).toBeVisible();
    await expect(
      statusBadge(page, 'Publicada v2, com alterações não publicadas'),
    ).toBeVisible();
  });

  test('compara duas versões e mostra o bloco que mudou', async ({
    page,
    processes,
  }) => {
    await openEditor(page);
    await renameFirstStep(page);
    await publish(page, 2);
    await expect
      .poll(() => processes.versionNumbers(MAIN_PROCESS_ID))
      .toEqual([1, 2]);

    await versionsButton(page).click();
    const versions = dialog(page, `Versões de ${EXAMPLE_PROCESS}`);
    await versions.getByRole('button', { name: 'Comparar revisões' }).click();
    await versions
      .getByLabel('Comparar', { exact: true })
      .selectOption({ label: 'Versão 1' });
    await versions
      .getByLabel('com', { exact: true })
      .selectOption({ label: 'Versão 2' });
    await versions
      .getByRole('button', { name: 'Comparar', exact: true })
      .click();

    const blocks = versions.getByRole('region', { name: 'Blocos (1)' });
    await expect(blocks).toContainText(RENAMED_STEP);
    await expect(blocks).toContainText('Mudou: título');
  });

  test('desativa uma versão e ela sai de novos inícios', async ({
    page,
    processes,
  }) => {
    await openEditor(page);
    await renameFirstStep(page);
    await publish(page, 2);

    await versionsButton(page).click();
    const versions = dialog(page, `Versões de ${EXAMPLE_PROCESS}`);
    await versions
      .getByRole('button', { name: 'Desativar a versão 1' })
      .click();
    await versions
      .getByRole('button', { name: 'Confirmar a desativação da versão 1' })
      .click();

    await expect(
      versions.getByRole('listitem').filter({ hasText: 'Versão 1' }),
    ).toContainText('Desativada');
    await expect
      .poll(() =>
        processes.find(MAIN_PROCESS_ID)?.versions.map((item) => item.active),
      )
      .toEqual([false, true]);
  });

  test('mostra o motivo quando o serviço recusa o desenho na publicação', async ({
    page,
    processes,
  }) => {
    processes.rejectNextPublication([
      {
        code: 'missing_input',
        severity: 'error',
        nodeId: 'task-1',
        message: 'Primeira etapa não tem conexão de entrada.',
      },
    ]);
    await openEditor(page);
    await renameFirstStep(page);

    await publishButton(page).click();

    await expect(
      page.getByText('O desenho tem erros. Corrija-os para publicar.'),
    ).toBeVisible();
    expect(processes.versionNumbers(MAIN_PROCESS_ID)).toEqual([1]);
  });

  test('o vínculo novo oferece a versão publicada mais nova, e o card segue o desenho dela', async ({
    page,
    processes,
  }) => {
    await openEditor(page);
    await renameFirstStep(page);
    await publish(page, 2);
    await expect
      .poll(() => processes.versionNumbers(MAIN_PROCESS_ID))
      .toEqual([1, 2]);

    await openBoard(page);
    const settings = await openBoardSettings(page);
    const bindings = bindingsField(settings);
    await bindings.getByRole('button', { name: 'Vincular processo' }).click();
    const version = bindings.getByLabel('Versão publicada');
    await expect(version.getByRole('option')).toHaveText([
      'Versão 2',
      'Versão 1',
    ]);
    await expect(version).toHaveValue('2');
    await bindings.getByRole('button', { name: 'Ativar vínculo' }).click();
    await expect(bindings).toContainText(`${EXAMPLE_PROCESS}, versão 2`);
    await settings.getByRole('button', { name: 'Salvar' }).click();
    await expect(settings).toBeHidden();

    const section = await openCardProcess({ page, cardTitle: 'Item 1' });
    await startLinkedProcess({
      section,
      binding: `${EXAMPLE_PROCESS}, versão 2`,
    });
    await expect(runStep({ section, name: RENAMED_STEP })).toBeVisible();
  });
});
