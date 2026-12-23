import { readFileSync } from 'node:fs';

import {
  type Download,
  expect,
  type Locator,
  type Page,
} from '@playwright/test';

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

const PROCESS_ID = 'process-contract';
const PROCESS_NAME = 'Assinatura de contrato';
const STEP = 'Anexar o contrato';
const FIELD = 'Contrato';
const FIELD_ID = 'f-contrato';
const EXAMPLE_STEP = 'Primeira etapa';
const FILE_TYPE = 'Arquivo';
const ONE_KB = 1024;
const TYPE_REFUSED = 'Este campo não aceita este tipo de arquivo.';
const SIZE_REFUSED = 'O arquivo é maior do que o campo aceita.';

const CONTRACT_FIELD: JsonObject = {
  id: FIELD_ID,
  label: FIELD,
  type: 'file',
  required: true,
  file: { types: ['pdf'], maxBytes: ONE_KB },
};

interface ChosenFile {
  readonly name: string;
  readonly mimeType: string;
  readonly buffer: Buffer;
}

function pdf(name: string, text = 'contrato assinado'): ChosenFile {
  return { name, mimeType: 'application/pdf', buffer: Buffer.from(text) };
}

/** Início > "Anexar o contrato" (a tarefa humana que pede o arquivo) > Fim. */
function contractDocument(): JsonObject {
  return draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      {
        id: 'attach',
        type: 'human-task',
        position: { x: 0, y: 120 },
        data: { label: STEP, role: 'Jurídico', fields: [CONTRACT_FIELD] },
      },
      endNode({ x: 40, y: 300 }),
    ],
    edges: [
      connect({ source: 'start', target: 'attach' }),
      connect({ source: 'attach', target: 'end' }),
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

/** Inicia a assinatura por um card e abre a decisão da etapa que pede o arquivo. */
async function openAttachment({
  page,
  board,
  processes,
  runs,
}: StartedParams): Promise<StartedStep> {
  const document = contractDocument();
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
  runs.script({ processId: PROCESS_ID, stops: [['attach']] });
  await openBoard(page);
  const section = await openCardProcess({ page, cardTitle: 'Item 1' });
  await startLinkedProcess({ section, binding: `${PROCESS_NAME}, versão 1` });
  const dialog = await openStepDecision({ page, section, stepName: STEP });
  return { section, dialog };
}

function fileInput(owner: Locator): Locator {
  return owner.getByLabel(FIELD, { exact: true });
}

function sentNotice(owner: Locator, name: string): Locator {
  return owner.getByText(`Arquivo enviado: ${name}`);
}

function conclude(dialog: Locator): Locator {
  return dialog.getByRole('button', { name: 'Concluir etapa' });
}

/** Os nomes dos arquivos que chegaram ao `task`, na ordem do envio. */
function sentNames(runs: ProcessRuns): readonly string[] {
  return runs.world.files.map((file) => file.name);
}

/** Conta os pedidos de envio de arquivo que saem do navegador a partir daqui. */
function countUploads(page: Page): () => number {
  let total = 0;
  page.on('request', (request) => {
    if (request.method() === 'POST' && request.url().endsWith('/files')) {
      total += 1;
    }
  });
  return () => total;
}

/** O valor que a decisão da etapa deixou no campo de arquivo. */
function decidedFile(runs: ProcessRuns): unknown {
  const task = runs.world.tasks.find(
    (candidate) => candidate.stepName === STEP,
  );
  return task?.decision?.values?.[FIELD_ID];
}

/** Abre os dados do processo e baixa o arquivo pelo botão dele. */
async function downloadFrom(owner: Locator, name: string): Promise<Download> {
  await owner
    .getByRole('button', { name: 'Dados do processo (1 etapa)' })
    .click();
  const data = owner.getByRole('list', { name: 'Dados do processo' });
  const started = owner.page().waitForEvent('download');
  await data.getByRole('button', { name: `Baixar ${name}` }).click();
  return started;
}

/** O construtor da primeira etapa com um campo de arquivo. */
async function buildFileForm(page: Page): Promise<Locator> {
  await openEditor(page);
  await selectNode(page, EXAMPLE_STEP);
  const builder = await openFormBuilder(page, EXAMPLE_STEP);
  await includeNamedField({ builder, type: FILE_TYPE, name: FIELD });
  return builder;
}

test.describe('campo de arquivo: construtor', () => {
  test('escolhe os tipos e o tamanho e os mantém ao abrir de novo', async ({
    page,
  }) => {
    const builder = await buildFileForm(page);
    await builder.getByLabel('Imagem', { exact: true }).uncheck();
    await builder.getByLabel('Planilha', { exact: true }).check();
    await builder
      .getByLabel(`Tamanho máximo em KB do campo ${FIELD}`)
      .fill('200');
    await closeFormBuilder(builder);

    await expect(
      summaryLines(page).filter({ hasText: `${FIELD} (${FILE_TYPE}` }),
    ).toHaveCount(1);

    const reopened = await openFormBuilder(page, EXAMPLE_STEP);
    await selectField(reopened, FIELD);
    await expect(reopened.getByLabel('PDF', { exact: true })).toBeChecked();
    await expect(
      reopened.getByLabel('Imagem', { exact: true }),
    ).not.toBeChecked();
    await expect(
      reopened.getByLabel('Planilha', { exact: true }),
    ).toBeChecked();
    await expect(
      reopened.getByLabel(`Tamanho máximo em KB do campo ${FIELD}`),
    ).toHaveValue('200');
  });

  test('a prévia aceita um arquivo sem enviá-lo', async ({ page, runs }) => {
    const builder = await buildFileForm(page);
    await builder.getByRole('tab', { name: 'Prévia' }).click();
    const preview = builder.getByRole('region', {
      name: 'Prévia do formulário',
    });

    await fileInput(preview).setInputFiles(pdf('modelo.pdf'));

    await expect(sentNotice(preview, 'modelo.pdf')).toBeVisible();
    expect(sentNames(runs)).toEqual([]);
  });

  test('leva o campo do construtor até a tarefa, com os tipos aceitos', async ({
    page,
    board,
    processes,
  }) => {
    await closeFormBuilder(await buildFileForm(page));

    const { dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });

    await expect(fileInput(dialog)).toHaveAttribute(
      'accept',
      '.pdf,.jpg,.jpeg,.png,.webp',
    );
    await expect(dialog).toContainText('Aceita PDF, Imagem, até 500 KB.');
  });
});

test.describe('campo de arquivo: tarefa', () => {
  test('envia o arquivo, conclui a etapa e o cartão baixa o mesmo conteúdo', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { section, dialog } = await openAttachment({
      page,
      board,
      processes,
      runs,
    });

    await fileInput(dialog).setInputFiles(pdf('contrato.pdf'));
    await expect(sentNotice(dialog, 'contrato.pdf')).toBeVisible();
    await conclude(dialog).click();
    await expect(dialog).toBeHidden();

    expect(decidedFile(runs)).toMatchObject({
      name: 'contrato.pdf',
      mediaType: 'application/pdf',
      size: 'contrato assinado'.length,
    });
    const download = await downloadFrom(section, 'contrato.pdf');
    expect(download.suggestedFilename()).toBe('contrato.pdf');
    expect(readFileSync(await download.path(), 'utf8')).toBe(
      'contrato assinado',
    );
  });

  test('a tela da execução também baixa o arquivo', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { dialog } = await openAttachment({
      page,
      board,
      processes,
      runs,
    });
    await fileInput(dialog).setInputFiles(pdf('contrato.pdf'));
    await expect(sentNotice(dialog, 'contrato.pdf')).toBeVisible();
    await conclude(dialog).click();
    await expect(dialog).toBeHidden();

    const runId = runs.world.runs[0].runId;
    await page.goto(`/processos/execucao?run=${runId}`);

    const download = await downloadFrom(page.getByRole('main'), 'contrato.pdf');
    expect(download.suggestedFilename()).toBe('contrato.pdf');
  });

  test('trocar e remover valem o último arquivo, e o obrigatório é cobrado', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { dialog } = await openAttachment({
      page,
      board,
      processes,
      runs,
    });
    await fileInput(dialog).setInputFiles(pdf('primeiro.pdf'));
    await expect(sentNotice(dialog, 'primeiro.pdf')).toBeVisible();

    await dialog
      .getByRole('button', { name: `Remover o arquivo de ${FIELD}` })
      .press('Enter');
    await expect(sentNotice(dialog, 'primeiro.pdf')).toHaveCount(0);
    await expect(fileInput(dialog)).toBeFocused();
    await conclude(dialog).click();
    await expect(dialog.getByRole('alert').first()).toContainText(
      `Preencha: ${FIELD}.`,
    );

    await fileInput(dialog).setInputFiles(pdf('segundo.pdf'));
    await expect(sentNotice(dialog, 'segundo.pdf')).toBeVisible();
    await fileInput(dialog).setInputFiles(pdf('final.pdf'));
    await expect(sentNotice(dialog, 'final.pdf')).toBeVisible();
    await conclude(dialog).click();
    await expect(dialog).toBeHidden();

    expect(sentNames(runs)).toEqual([
      'primeiro.pdf',
      'segundo.pdf',
      'final.pdf',
    ]);
    expect(decidedFile(runs)).toMatchObject({ name: 'final.pdf' });
  });

  test('recusa o tipo e o tamanho antes de enviar', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { dialog } = await openAttachment({
      page,
      board,
      processes,
      runs,
    });
    const uploads = countUploads(page);

    await fileInput(dialog).setInputFiles({
      name: 'contrato.exe',
      mimeType: 'application/pdf',
      buffer: Buffer.from('programa'),
    });
    await expect(dialog.getByText(TYPE_REFUSED)).toBeVisible();

    await fileInput(dialog).setInputFiles(
      pdf('grande.pdf', 'x'.repeat(ONE_KB + 1)),
    );
    await expect(dialog.getByText(SIZE_REFUSED)).toBeVisible();
    await expect(dialog.getByText(TYPE_REFUSED)).toHaveCount(0);
    await expect(
      dialog.getByRole('button', { name: 'Tentar de novo' }),
    ).toHaveCount(0);
    expect(uploads()).toBe(0);
  });

  test('a falha do envio deixa tentar de novo com o mesmo arquivo', async ({
    page,
    board,
    processes,
    runs,
    mockScenario,
  }) => {
    const { dialog } = await openAttachment({
      page,
      board,
      processes,
      runs,
    });

    await mockScenario.start('unavailable');
    await fileInput(dialog).setInputFiles(pdf('contrato.pdf'));
    const retry = dialog.getByRole('button', { name: 'Tentar de novo' });
    await expect(retry).toBeVisible();
    expect(sentNames(runs)).toEqual([]);

    await mockScenario.stop();
    await retry.click();
    await expect(sentNotice(dialog, 'contrato.pdf')).toBeVisible();
    await conclude(dialog).click();

    await expect(dialog).toBeHidden();
    expect(sentNames(runs)).toEqual(['contrato.pdf']);
  });
});
