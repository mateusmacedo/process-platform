import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  openStepDecision,
  startLinkedProcess,
} from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import {
  closeFormBuilder,
  includeNamedField,
  openFormBuilder,
  openPublishedStepDecision,
  selectField,
  summaryLines,
} from './support/form-builder-screen';
import {
  connect,
  draftDocument,
  endNode,
  startNode,
} from './support/process-drafts';
import { openEditor, selectNode } from './support/process-editor-screen';
import type { JsonObject } from './support/process-service/records';
import type { ProcessWorld } from './support/process-service/world';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-company';
const PROCESS_NAME = 'Cadastro de empresa';
const STEP = 'Cadastrar';
const GROUP = 'Sócios';
const NAME = 'Nome';
const DOCUMENT = 'Documento';
const MANAGER = 'Administrador';
const EXAMPLE_STEP = 'Primeira etapa';
const GROUP_TYPE = 'Grupo que se repete';

const PARTNERS_FIELD: JsonObject = {
  id: 'f-socios',
  label: GROUP,
  type: 'group',
  required: true,
  fields: [
    { id: 's-nome', label: NAME, type: 'text', required: true },
    { id: 's-doc', label: DOCUMENT, type: 'text', required: true },
    { id: 's-adm', label: MANAGER, type: 'checkbox', required: false },
  ],
};

/** Início > Cadastrar (a tarefa humana que pede os sócios) > Fim. */
function companyDocument(): JsonObject {
  return draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      {
        id: 'register',
        type: 'human-task',
        position: { x: 0, y: 120 },
        data: { label: STEP, role: 'Cadastro', fields: [PARTNERS_FIELD] },
      },
      endNode({ x: 40, y: 300 }),
    ],
    edges: [
      connect({ source: 'start', target: 'register' }),
      connect({ source: 'register', target: 'end' }),
    ],
  });
}

interface StartedParams {
  readonly page: Page;
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  readonly runs: ProcessRuns;
}

interface StartedStep {
  readonly section: Locator;
  readonly dialog: Locator;
}

/** Inicia o cadastro por um card e abre a decisão da etapa que pede os sócios. */
async function openRegistration({
  page,
  board,
  processes,
  runs,
}: StartedParams): Promise<StartedStep> {
  const document = companyDocument();
  processes.seed({
    id: PROCESS_ID,
    name: PROCESS_NAME,
    draft: document,
    versions: [{ document }],
  });
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: PROCESS_ID },
  });
  runs.script({ processId: PROCESS_ID, stops: [['register']] });
  await openBoard(page);
  const section = await openCardProcess({ page, cardTitle: 'Item 1' });
  await startLinkedProcess({ section, binding: `${PROCESS_NAME}, versão 1` });
  const dialog = await openStepDecision({ page, section, stepName: STEP });
  return { section, dialog };
}

function row(dialog: Locator, number: number): Locator {
  return dialog.getByRole('group', { name: `${GROUP}, linha ${number}` });
}

function cell(line: Locator, name: string): Locator {
  return line.getByLabel(new RegExp(`, linha \\d+, ${name}$`));
}

function addRow(dialog: Locator): Locator {
  return dialog.getByRole('button', { name: 'Adicionar linha' });
}

function conclude(dialog: Locator): Locator {
  return dialog.getByRole('button', { name: 'Concluir etapa' });
}

interface PartnerParams {
  readonly line: Locator;
  readonly name: string;
  readonly document: string;
}

async function fillPartner({ line, name, document }: PartnerParams) {
  await cell(line, NAME).fill(name);
  await cell(line, DOCUMENT).fill(document);
}

/** O construtor da primeira etapa com o grupo dos sócios: o nome obrigatório e a caixa de administrador. */
async function buildPartnersForm(page: Page): Promise<Locator> {
  await openEditor(page);
  await selectNode(page, EXAMPLE_STEP);
  const builder = await openFormBuilder(page, EXAMPLE_STEP);
  await includeNamedField({ builder, type: GROUP_TYPE, name: GROUP });
  await builder.getByLabel('Nome do subcampo 1').fill(NAME);
  await builder.getByLabel(`Subcampo ${NAME} obrigatório`).check();
  await builder.getByRole('button', { name: 'Acrescentar subcampo' }).click();
  await builder.getByLabel('Nome do subcampo 2').fill(MANAGER);
  await builder
    .getByLabel(`Tipo do subcampo ${MANAGER}`)
    .selectOption({ label: 'Caixa de marcação' });
  return builder;
}

/** Os valores que a decisão da etapa levou ao `task`. */
function decidedValues(runs: ProcessRuns): unknown {
  const task = runs.world.tasks.find(
    (candidate) => candidate.stepName === STEP,
  );
  return task?.decision?.values;
}

test.describe('grupo de campos: construtor', () => {
  test('monta os subcampos, mostra-os no resumo e os mantém ao abrir de novo', async ({
    page,
  }) => {
    const builder = await buildPartnersForm(page);
    await closeFormBuilder(builder);

    const summary = summaryLines(page).filter({ hasText: GROUP_TYPE });
    await expect(summary.first()).toContainText(`${NAME} (`);
    await expect(summary.first()).toContainText(`${MANAGER} (`);

    const reopened = await openFormBuilder(page, EXAMPLE_STEP);
    await selectField(reopened, GROUP);
    await expect(reopened.getByLabel('Nome do subcampo 1')).toHaveValue(NAME);
    await expect(
      reopened.getByLabel(`Subcampo ${NAME} obrigatório`),
    ).toBeChecked();
    await expect(reopened.getByLabel('Nome do subcampo 2')).toHaveValue(
      MANAGER,
    );
  });

  test('muda a ordem e remove subcampos pelo teclado, sem perder o foco', async ({
    page,
  }) => {
    const builder = await buildPartnersForm(page);

    await builder
      .getByRole('button', { name: `Subir o subcampo ${MANAGER}` })
      .press('Enter');

    await expect(builder.getByLabel('Nome do subcampo 1')).toHaveValue(MANAGER);
    await expect(
      builder.getByRole('button', { name: `Descer o subcampo ${MANAGER}` }),
    ).toBeFocused();
    await builder
      .getByRole('button', { name: `Remover o subcampo ${MANAGER}` })
      .press('Enter');
    await expect(builder.getByLabel('Nome do subcampo 1')).toHaveValue(NAME);
    await expect(builder.getByLabel('Nome do subcampo 2')).toHaveCount(0);
  });

  test('repete as linhas na prévia', async ({ page }) => {
    const builder = await buildPartnersForm(page);
    await builder.getByRole('tab', { name: 'Prévia' }).click();
    const preview = builder.getByRole('region', {
      name: 'Prévia do formulário',
    });

    await cell(row(preview, 1), NAME).fill('Ana');
    await addRow(preview).click();

    await expect(cell(row(preview, 2), NAME)).toBeFocused();
    await expect(cell(row(preview, 1), NAME)).toHaveValue('Ana');
  });

  test('leva o grupo do construtor até a tarefa', async ({
    page,
    board,
    processes,
  }) => {
    await closeFormBuilder(await buildPartnersForm(page));

    const { dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });

    await expect(cell(row(dialog, 1), NAME)).toBeVisible();
    await expect(cell(row(dialog, 1), MANAGER)).toBeVisible();
  });
});

test.describe('grupo de campos: tarefa', () => {
  test('envia uma linha por sócio, sem a linha em branco, e o cartão mostra as linhas', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { section, dialog } = await openRegistration({
      page,
      board,
      processes,
      runs,
    });
    await fillPartner({ line: row(dialog, 1), name: 'Ana', document: '111' });
    await cell(row(dialog, 1), MANAGER).check();
    await addRow(dialog).click();
    await fillPartner({ line: row(dialog, 2), name: 'Bia', document: '222' });
    await addRow(dialog).click();
    await expect(row(dialog, 3)).toBeVisible();

    await conclude(dialog).click();
    await expect(dialog).toBeHidden();

    expect(decidedValues(runs)).toEqual({
      'f-socios': [
        { 's-nome': 'Ana', 's-doc': '111', 's-adm': true },
        { 's-nome': 'Bia', 's-doc': '222', 's-adm': false },
      ],
    });
    await section
      .getByRole('button', { name: 'Dados do processo (1 etapa)' })
      .click();
    const data = section.getByRole('list', { name: 'Dados do processo' });
    await expect(data).toContainText(
      'Linha 1: Nome: Ana, Documento: 111, Administrador: Sim',
    );
    await expect(data).toContainText(
      'Linha 2: Nome: Bia, Documento: 222, Administrador: Não',
    );
  });

  test('diz em qual linha falta o subcampo obrigatório e conclui depois de preenchido', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { section, dialog } = await openRegistration({
      page,
      board,
      processes,
      runs,
    });
    await fillPartner({ line: row(dialog, 1), name: 'Ana', document: '111' });
    await addRow(dialog).click();
    await cell(row(dialog, 2), NAME).fill('Bia');

    await conclude(dialog).click();

    await expect(dialog.getByRole('alert')).toHaveText(
      `Preencha: ${GROUP}, linha 2: ${DOCUMENT}.`,
    );
    await expect(row(dialog, 2)).toContainText('Preencha este campo.');
    await cell(row(dialog, 2), DOCUMENT).fill('222');
    await conclude(dialog).click();

    await expect(dialog).toBeHidden();
    await expect(section).toContainText('O processo terminou: Concluído.');
  });

  test('cobra ao menos uma linha do grupo obrigatório', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { dialog } = await openRegistration({
      page,
      board,
      processes,
      runs,
    });

    await conclude(dialog).click();

    await expect(dialog.getByRole('alert')).toHaveText(`Preencha: ${GROUP}.`);
    await expect(dialog).toContainText(
      'Adicione ao menos uma linha preenchida.',
    );
  });

  test('acrescenta e tira linhas pelo teclado, sem perder o foco nem o que foi digitado', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { dialog } = await openRegistration({
      page,
      board,
      processes,
      runs,
    });
    await fillPartner({ line: row(dialog, 1), name: 'Ana', document: '111' });

    await addRow(dialog).press('Enter');
    await expect(cell(row(dialog, 2), NAME)).toBeFocused();
    await page.keyboard.type('Bia');
    await dialog
      .getByRole('button', { name: 'Remover linha 1' })
      .press('Enter');

    await expect(row(dialog, 2)).toHaveCount(0);
    await expect(cell(row(dialog, 1), NAME)).toHaveValue('Bia');
    await expect(addRow(dialog)).toBeFocused();
  });
});
