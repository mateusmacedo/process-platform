import { expect, type Locator, type Page } from '@playwright/test';

import {
  closeFormBuilder,
  fieldCard,
  includeNamedField,
  openFormBuilder,
  openPublishedStepDecision,
  selectField,
  showOnlyWhenChosen,
} from './support/form-builder-screen';
import { openEditor, selectNode } from './support/process-editor-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const STEP = 'Primeira etapa';
const PERSON_TYPE = 'Tipo de pessoa';
const COMPANY_ID = 'CNPJ';
const COMPANY = 'Empresa';
const INDIVIDUAL = 'Física';
const COMPANY_ID_VALUE = '11222333000181';

/** O formulário com o tipo de pessoa e o CNPJ obrigatório, que só a empresa vê. */
async function buildConditionalForm(page: Page): Promise<Locator> {
  await openEditor(page);
  await selectNode(page, STEP);
  const builder = await openFormBuilder(page, STEP);
  await includeNamedField({
    builder,
    type: 'Lista de opções',
    name: PERSON_TYPE,
  });
  await builder
    .getByLabel(`Opções do campo ${PERSON_TYPE}`)
    .fill(`${INDIVIDUAL}\n${COMPANY}`);
  await includeNamedField({ builder, type: 'Texto curto', name: COMPANY_ID });
  await builder.getByLabel(`Campo ${COMPANY_ID} obrigatório`).check();
  await showOnlyWhenChosen({
    builder,
    field: COMPANY_ID,
    cited: PERSON_TYPE,
    option: COMPANY,
  });
  return builder;
}

function field(form: Locator, name: string): Locator {
  return form.getByLabel(name, { exact: true });
}

test.describe('campos condicionais: construtor', () => {
  test('marca o campo como condicional e explica a regra numa frase', async ({
    page,
  }) => {
    const builder = await buildConditionalForm(page);

    await expect(fieldCard(builder, COMPANY_ID)).toContainText('Condicional');
    await expect(builder).toContainText(
      `Aparece quando ${PERSON_TYPE} for igual a ${COMPANY}.`,
    );
    await expect(builder).toContainText(
      'Por ser obrigatório, ele só é cobrado quando aparece.',
    );
  });

  test('escolhe quando mostrar pelo teclado, sem perder o foco', async ({
    page,
  }) => {
    const builder = await buildConditionalForm(page);
    const always = builder.getByRole('radio', { name: 'Sempre' });
    const when = builder.getByRole('radio', { name: 'Só quando...' });

    await when.focus();
    await when.press('ArrowLeft');

    await expect(always).toBeChecked();
    await expect(always).toBeFocused();
    await expect(fieldCard(builder, COMPANY_ID)).not.toContainText(
      'Condicional',
    );
  });

  test('avisa no cartão quando o campo que decide vai para depois', async ({
    page,
  }) => {
    const builder = await buildConditionalForm(page);

    await builder
      .getByRole('button', { name: `Subir o campo ${COMPANY_ID}` })
      .click();

    await expect(fieldCard(builder, COMPANY_ID)).toContainText(
      'Regra sem efeito.',
    );
  });

  test('segue a regra na prévia', async ({ page }) => {
    const builder = await buildConditionalForm(page);
    await builder.getByRole('tab', { name: 'Prévia' }).click();
    const preview = builder.getByRole('region', {
      name: 'Prévia do formulário',
    });
    await expect(field(preview, PERSON_TYPE)).toBeVisible();
    await expect(field(preview, COMPANY_ID)).toHaveCount(0);

    await field(preview, PERSON_TYPE).selectOption(COMPANY);

    await expect(field(preview, COMPANY_ID)).toBeVisible();
  });

  test('mantém a regra ao fechar e abrir o construtor', async ({ page }) => {
    const builder = await buildConditionalForm(page);
    await closeFormBuilder(builder);

    const reopened = await openFormBuilder(page, STEP);
    await selectField(reopened, COMPANY_ID);

    await expect(
      reopened.getByRole('radio', { name: 'Só quando...' }),
    ).toBeChecked();
    await expect(
      reopened.getByLabel(`Valor da regra do campo ${COMPANY_ID}`),
    ).toHaveValue(COMPANY);
  });
});

test.describe('campos condicionais: tarefa', () => {
  test('não cobra o campo obrigatório que a resposta oculta', async ({
    page,
    board,
    processes,
  }) => {
    await closeFormBuilder(await buildConditionalForm(page));
    const { section, dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });

    await field(dialog, PERSON_TYPE).selectOption(INDIVIDUAL);
    await expect(field(dialog, COMPANY_ID)).toHaveCount(0);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(section).toContainText('O processo terminou: Concluído.');
  });

  test('cobra o campo quando a resposta o faz aparecer', async ({
    page,
    board,
    processes,
  }) => {
    await closeFormBuilder(await buildConditionalForm(page));
    const { section, dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });
    await field(dialog, PERSON_TYPE).selectOption(COMPANY);
    await expect(field(dialog, COMPANY_ID)).toBeVisible();

    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      `Preencha: ${COMPANY_ID}.`,
    );
    await field(dialog, COMPANY_ID).fill(COMPANY_ID_VALUE);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(section).toContainText('O processo terminou: Concluído.');
  });

  test('devolve o que foi digitado quando o campo reaparece e não envia o que ficou oculto', async ({
    page,
    board,
    processes,
  }) => {
    await closeFormBuilder(await buildConditionalForm(page));
    const { dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });
    await field(dialog, PERSON_TYPE).selectOption(COMPANY);
    await field(dialog, COMPANY_ID).fill(COMPANY_ID_VALUE);
    await field(dialog, PERSON_TYPE).selectOption(INDIVIDUAL);
    await expect(field(dialog, COMPANY_ID)).toHaveCount(0);
    await field(dialog, PERSON_TYPE).selectOption(COMPANY);
    await expect(field(dialog, COMPANY_ID)).toHaveValue(COMPANY_ID_VALUE);
    await field(dialog, PERSON_TYPE).selectOption(INDIVIDUAL);

    const decision = page.waitForRequest(
      (request) =>
        request.method() === 'POST' &&
        new URL(request.url()).pathname.endsWith('/decisions'),
    );
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
    const { values } = (await decision).postDataJSON();

    expect(Object.values(values)).toEqual([INDIVIDUAL]);
  });
});
