import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  openStepDecision,
  startLinkedProcess,
} from './support/card-process-screen';
import { ERP_CONNECTION } from './support/connection-seeds';
import type { ProcessRuns } from './support/execution/process-runs';
import {
  closeFormBuilder,
  includeNamedField,
  openFormBuilder,
  selectField,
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

const PROCESS_ID = 'process-suppliers';
const PROCESS_NAME = 'Cadastro de fornecedores';
const STEP = 'Cadastrar';
const GROUP = 'Fornecedores';
const REFUSED = 'CNPJ não encontrado na Receita.';
const GOOD_VALUE = '11222333000181';
const BAD_VALUE = '00000000000000';

const SUPPLIERS_FIELD: JsonObject = {
  id: 'f-fornecedores',
  label: GROUP,
  type: 'group',
  required: true,
  fields: [
    {
      id: 's-cnpj',
      label: 'CNPJ',
      type: 'text',
      required: true,
      check: {
        connectionId: ERP_CONNECTION.connectionId,
        path: '/cnpj/v1/{valor}',
        message: REFUSED,
        whenUnavailable: 'block',
      },
    },
    {
      id: 's-cidades',
      label: 'Cidades',
      type: 'list',
      itemType: 'text',
      required: false,
    },
    {
      id: 's-contrato',
      label: 'Contrato',
      type: 'file',
      required: false,
      file: { types: ['pdf'], maxBytes: 512000 },
    },
  ],
};

/** Início > Cadastrar (a tarefa humana que pede os fornecedores) > Fim. */
function suppliersDocument(): JsonObject {
  return draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      {
        id: 'register',
        type: 'human-task',
        position: { x: 0, y: 120 },
        data: { label: STEP, role: 'Compras', fields: [SUPPLIERS_FIELD] },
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

async function openRegistration({
  page,
  board,
  processes,
  runs,
}: StartedParams): Promise<Locator> {
  const document = suppliersDocument();
  processes.connections.seed(ERP_CONNECTION);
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
  return openStepDecision({ page, section, stepName: STEP });
}

function cell(owner: Locator, row: number, name: string): Locator {
  return owner.getByLabel(`${GROUP}, linha ${row}, ${name}`, { exact: true });
}

test.describe('grupo com conferência, lista e arquivo', () => {
  test('tem nome acessível em cada célula, recusa na célula e conclui depois de corrigida', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const dialog = await openRegistration({ page, board, processes, runs });
    await expect(
      dialog.getByRole('textbox', { name: `${GROUP}, linha 1, CNPJ` }),
    ).toBeVisible();
    await expect(
      dialog.getByRole('group', { name: `${GROUP}, linha 1, Cidades` }),
    ).toBeVisible();
    await expect(cell(dialog, 1, 'Contrato')).toBeAttached();

    await cell(dialog, 1, 'CNPJ').fill(GOOD_VALUE);
    await cell(dialog, 1, 'CNPJ').blur();
    await cell(dialog, 1, 'Contrato').setInputFiles({
      name: 'contrato.pdf',
      mimeType: 'application/pdf',
      buffer: Buffer.from('contrato assinado'),
    });
    await expect(dialog).toContainText('contrato.pdf');
    await dialog
      .getByRole('button', { name: 'Adicionar linha' })
      .press('Enter');
    await expect(cell(dialog, 2, 'CNPJ')).toBeFocused();
    await cell(dialog, 2, 'CNPJ').fill(BAD_VALUE);
    await cell(dialog, 2, 'CNPJ').blur();
    await expect(dialog.getByText('Aceito pela API.')).toHaveCount(2);
    runs.world.fieldApi.refuse(BAD_VALUE);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog.getByRole('alert').first()).toContainText(
      `${GROUP}, linha 2, CNPJ: ${REFUSED}`,
    );
    await expect(cell(dialog, 2, 'CNPJ')).toBeFocused();
    await expect(cell(dialog, 2, 'CNPJ')).toHaveAttribute(
      'aria-invalid',
      'true',
    );

    await cell(dialog, 2, 'CNPJ').fill(GOOD_VALUE);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    const task = runs.world.tasks.find(({ stepName }) => stepName === STEP);
    expect(task?.decision?.values).toMatchObject({
      'f-fornecedores': [
        { 's-cnpj': GOOD_VALUE, 's-contrato': { name: 'contrato.pdf' } },
        { 's-cnpj': GOOD_VALUE },
      ],
    });
  });

  test('o editor liga a conferência a um subcampo e a mantém ao abrir de novo', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    await openEditor(page);
    await selectNode(page, 'Primeira etapa');
    const builder = await openFormBuilder(page, 'Primeira etapa');
    await includeNamedField({
      builder,
      type: 'Grupo que se repete',
      name: GROUP,
    });
    await builder.getByLabel('Nome do subcampo 1').fill('CNPJ');
    await builder.getByLabel('Conferir o campo CNPJ numa API').check();
    await builder
      .getByLabel('Conexão que confere o campo CNPJ')
      .selectOption({ label: ERP_CONNECTION.name });
    await builder
      .getByLabel('Caminho da conferência do campo CNPJ')
      .fill('/cnpj/v1/{valor}');
    await builder.getByLabel('Mensagem de recusa do campo CNPJ').fill(REFUSED);
    await closeFormBuilder(builder);

    const reopened = await openFormBuilder(page, 'Primeira etapa');
    await selectField(reopened, GROUP);

    await expect(
      reopened.getByLabel('Caminho da conferência do campo CNPJ'),
    ).toHaveValue('/cnpj/v1/{valor}');
  });
});
