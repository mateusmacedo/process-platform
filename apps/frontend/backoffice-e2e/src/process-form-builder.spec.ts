import { expect, type Page } from '@playwright/test';

import { OTHER_PERSON } from './support/board-service/baseline';
import { mainProcessWith } from './support/editor-acceptance-drafts';
import {
  closeFormBuilder,
  expectFieldOrder,
  fieldCard,
  fieldKey,
  fieldSelectors,
  formArea,
  formBuilder,
  includeButton,
  includeField,
  includeNamedField,
  openBuilderButton,
  openFormBuilder,
  openPublishedStepDecision,
  paletteType,
  selectField,
  summaryLines,
  THREE_FIELDS_DRAFT,
  THREE_FIELDS_STEP,
  typePalette,
} from './support/form-builder-screen';
import { nodes, openEditor, selectNode } from './support/process-editor-screen';
import { memberSession, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const BASE_STEP = 'Primeira etapa';
/** Junto da borda de cima de um campo: o que é solto ali entra antes dele. */
const TOP_EDGE = { x: 60, y: 4 };
/** À esquerda da linha do campo, onde fica o ícone de mover e não há botão. */
const GRIP = { x: 14, y: 14 };

const PROCESS_READER = memberSession({
  person: OTHER_PERSON,
  permissions: ['processes:read'],
});

async function openBaseBuilder(page: Page) {
  await openEditor(page);
  await selectNode(page, BASE_STEP);
  return openFormBuilder(page, BASE_STEP);
}

/** Abre o construtor da etapa de três campos, semeada antes pelo teste. */
async function openSeededBuilder(page: Page) {
  await openEditor(page, { block: THREE_FIELDS_STEP });
  await selectNode(page, THREE_FIELDS_STEP);
  return openFormBuilder(page, THREE_FIELDS_STEP);
}

/**
 * Abre o construtor da etapa da base sem nenhum clique.
 *
 * WHY: ao terminar de abrir, a janela puxa o foco para si; esperar por isso evita que ela o tire do controle usado em
 * seguida.
 */
async function openBaseBuilderByKeyboard(page: Page) {
  await openEditor(page);
  await nodes(page).filter({ hasText: BASE_STEP }).press('Enter');
  await openBuilderButton(page).press('Enter');
  const builder = formBuilder(page, BASE_STEP);
  await expect(builder).toBeFocused();
  return builder;
}

test.describe('construtor de formulários: montagem com o mouse', () => {
  test('põe cada tipo arrastado da paleta na posição em que é solto', async ({
    page,
  }) => {
    const builder = await openBaseBuilder(page);

    await paletteType(builder, 'Número').dragTo(formArea(builder));
    await paletteType(builder, 'Data').dragTo(fieldCard(builder, 'Campo 1'), {
      targetPosition: TOP_EDGE,
    });
    await paletteType(builder, 'Texto curto').dragTo(
      fieldCard(builder, 'Campo 1'),
      { targetPosition: TOP_EDGE },
    );
    await closeFormBuilder(builder);

    await expect(summaryLines(page)).toHaveText([
      'Campo 2 (Data)',
      'Campo 3 (Texto curto)',
      'Campo 1 (Número)',
    ]);
  });

  test('reordena os campos quando um deles é arrastado para o começo', async ({
    page,
    processes,
  }) => {
    processes.seed(mainProcessWith(THREE_FIELDS_DRAFT));
    const builder = await openSeededBuilder(page);

    await fieldCard(builder, 'Vencimento').dragTo(fieldCard(builder, 'Valor'), {
      sourcePosition: GRIP,
      targetPosition: TOP_EDGE,
    });

    await expectFieldOrder(builder, ['Vencimento', 'Valor', 'Motivo']);
  });
});

test.describe('construtor de formulários: só com o teclado', () => {
  test('monta e reordena o formulário com o foco no botão que moveu o campo', async ({
    page,
  }) => {
    const builder = await openBaseBuilderByKeyboard(page);
    await includeButton(builder, 'Número').press('Enter');
    await includeButton(builder, 'Data').press('Enter');
    await includeButton(builder, 'Texto curto').press('Enter');
    const up = builder.getByRole('button', { name: 'Subir o campo Campo 3' });

    await up.press('Enter');

    await expectFieldOrder(builder, ['Campo 1', 'Campo 3', 'Campo 2']);
    await expect(up).toBeFocused();
    await expect(builder.getByRole('status')).toHaveText(
      'Campo 3 foi para a posição 2 de 3.',
    );
  });

  test('mantém o foco no botão quando o próprio cartão com o foco troca de lugar', async ({
    page,
  }) => {
    const builder = await openBaseBuilderByKeyboard(page);
    await includeButton(builder, 'Número').press('Enter');
    await includeButton(builder, 'Data').press('Enter');
    await includeButton(builder, 'Texto curto').press('Enter');
    const down = builder.getByRole('button', {
      name: 'Descer o campo Campo 1',
    });

    await down.press('Enter');

    await expectFieldOrder(builder, ['Campo 2', 'Campo 1', 'Campo 3']);
    await expect(down).toBeFocused();
  });

  test('passa o foco para "Descer" quando o campo movido chega ao começo', async ({
    page,
  }) => {
    const builder = await openBaseBuilderByKeyboard(page);
    await includeButton(builder, 'Número').press('Enter');
    await includeButton(builder, 'Data').press('Enter');

    await builder
      .getByRole('button', { name: 'Subir o campo Campo 2' })
      .press('Enter');

    await expectFieldOrder(builder, ['Campo 2', 'Campo 1']);
    await expect(
      builder.getByRole('button', { name: 'Descer o campo Campo 2' }),
    ).toBeFocused();
  });
});

test.describe('construtor de formulários: desfazer, refazer e atalhos', () => {
  test('desfaz e refaz a inclusão pelos botões do construtor', async ({
    page,
  }) => {
    const builder = await openBaseBuilder(page);
    await includeField(builder, 'Número');

    await builder.getByRole('button', { name: 'Desfazer' }).click();
    await expect(fieldSelectors(builder)).toHaveCount(0);
    await builder.getByRole('button', { name: 'Refazer' }).click();

    await expectFieldOrder(builder, ['Campo 1']);
  });

  test('desfaz e refaz a inclusão pelo teclado com o construtor aberto', async ({
    page,
  }) => {
    const builder = await openBaseBuilder(page);
    await includeField(builder, 'Número');

    await page.keyboard.press('ControlOrMeta+z');
    await expect(fieldSelectors(builder)).toHaveCount(0);
    await page.keyboard.press('ControlOrMeta+Shift+z');

    await expectFieldOrder(builder, ['Campo 1']);
  });

  test('mantém o bloco quando Delete é apertado com o construtor aberto', async ({
    page,
  }) => {
    const builder = await openBaseBuilder(page);
    await includeField(builder, 'Número');
    await page.evaluate('document.activeElement.blur()');

    await page.keyboard.press('Delete');
    await closeFormBuilder(builder);

    await expect(nodes(page)).toHaveCount(3);
  });
});

test.describe('construtor de formulários: foco depois de desfazer', () => {
  test('leva o foco ao formulário quando o botão usado se desliga', async ({
    page,
  }) => {
    const builder = await openBaseBuilderByKeyboard(page);
    await includeButton(builder, 'Número').press('Enter');
    const undo = builder.getByRole('button', { name: 'Desfazer' });

    await undo.press('Enter');

    await expect(undo).toBeDisabled();
    await expect(formArea(builder)).toBeFocused();
  });

  test('leva o foco ao formulário quando o atalho tira o campo com o foco', async ({
    page,
  }) => {
    const builder = await openBaseBuilderByKeyboard(page);
    await includeButton(builder, 'Número').press('Enter');
    await fieldSelectors(builder).focus();

    await page.keyboard.press('ControlOrMeta+z');

    await expect(fieldSelectors(builder)).toHaveCount(0);
    await expect(formArea(builder)).toBeFocused();
  });

  test('mantém o foco na janela quando a prévia está aberta', async ({
    page,
  }) => {
    const builder = await openBaseBuilderByKeyboard(page);
    await includeButton(builder, 'Número').press('Enter');
    await builder.getByRole('tab', { name: 'Prévia' }).click();
    const undo = builder.getByRole('button', { name: 'Desfazer' });

    await undo.press('Enter');

    await expect(undo).toBeDisabled();
    await expect(builder.locator(':focus:not(:disabled)')).toHaveCount(1);
  });
});

test.describe('construtor de formulários: nome e chave', () => {
  test('não toma a chave de outro campo enquanto o nome é digitado', async ({
    page,
    processes,
  }) => {
    processes.seed(mainProcessWith(THREE_FIELDS_DRAFT));
    const builder = await openSeededBuilder(page);
    await selectField(builder, 'Valor');
    const name = builder.getByLabel('Nome do campo 1', { exact: true });
    await name.press('ControlOrMeta+a');

    await name.pressSequentially('Motivo!');
    await expect(fieldKey(builder, 'Motivo!')).toHaveValue('motivo_2');
    await name.pressSequentially(' da compra');

    await expect(name).toBeFocused();
    await expect(fieldKey(builder, 'Motivo! da compra')).toHaveValue('');
    await selectField(builder, 'Motivo');
    await expect(fieldKey(builder, 'Motivo')).toHaveAttribute(
      'placeholder',
      'motivo',
    );
  });
});

test.describe('construtor de formulários: prévia', () => {
  test('mostra os controles da tarefa na ordem montada', async ({
    page,
    processes,
  }) => {
    processes.seed(mainProcessWith(THREE_FIELDS_DRAFT));
    const builder = await openSeededBuilder(page);
    await builder
      .getByRole('button', { name: 'Subir o campo Vencimento' })
      .click();

    await builder.getByRole('tab', { name: 'Prévia' }).click();

    await expect(
      builder.getByRole('region', { name: 'Prévia do formulário' }),
    ).toMatchAriaSnapshot(`
      - spinbutton "Valor"
      - textbox "Vencimento"
      - combobox "Motivo"
    `);
  });
});

test.describe('construtor de formulários: somente leitura', () => {
  test('mostra a quem só lê os campos, com as propriedades desligadas', async ({
    page,
    processes,
    signIn,
  }) => {
    processes.seed(mainProcessWith(THREE_FIELDS_DRAFT));
    await signIn(PROCESS_READER);
    const builder = await openSeededBuilder(page);

    await expectFieldOrder(builder, ['Valor', 'Motivo', 'Vencimento']);
    await selectField(builder, 'Motivo');

    await expect(builder.getByLabel('Nome do campo 2')).toBeDisabled();
    await expect(builder.getByLabel('Tipo do campo Motivo')).toBeDisabled();
    await expect(builder.getByLabel('Opções do campo Motivo')).toBeDisabled();
    await expect(builder.getByLabel('Campo Motivo obrigatório')).toBeDisabled();
  });

  test('não oferece a quem só lê nada que altere o formulário', async ({
    page,
    processes,
    signIn,
  }) => {
    processes.seed(mainProcessWith(THREE_FIELDS_DRAFT));
    await signIn(PROCESS_READER);

    const builder = await openSeededBuilder(page);

    await expect(fieldCard(builder, 'Valor')).toHaveAttribute(
      'draggable',
      'false',
    );
    await expect(typePalette(builder)).toHaveCount(0);
    await expect(
      builder.getByRole('button', {
        name: /^(Incluir|Subir|Descer|Remover|Desfazer|Refazer)/,
      }),
    ).toHaveCount(0);
  });
});

test.describe('construtor de formulários: ordem na tarefa', () => {
  test('pede na tarefa os campos na ordem montada', async ({
    page,
    board,
    processes,
  }) => {
    const builder = await openBaseBuilder(page);
    await includeNamedField({ builder, type: 'Número', name: 'Valor' });
    await includeNamedField({ builder, type: 'Data', name: 'Vencimento' });
    await builder
      .getByRole('button', { name: 'Subir o campo Vencimento' })
      .click();
    await closeFormBuilder(builder);

    const { dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });

    await expect(dialog).toMatchAriaSnapshot(`
      - textbox "Vencimento"
      - spinbutton "Valor"
    `);
  });
});
