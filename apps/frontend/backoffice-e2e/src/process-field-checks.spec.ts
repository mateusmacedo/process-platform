import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  openStepDecision,
  processSection,
  startLinkedProcess,
} from './support/card-process-screen';
import { ERP_CONNECTION } from './support/connection-seeds';
import type { ProcessRuns } from './support/execution/process-runs';
import type { DecisionRecord } from './support/execution/records';
import {
  closeFormBuilder,
  includeNamedField,
  openFormBuilder,
  openPublishedStepDecision,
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

const PROCESS_ID = 'process-supplier';
const PROCESS_NAME = 'Cadastro de fornecedor';
const STEP = 'Informar o fornecedor';
const FIELD = 'CNPJ';
const FIELD_ID = 'f-cnpj';
const EXAMPLE_STEP = 'Primeira etapa';
const TEXT_TYPE = 'Texto curto';
const CHECK_PATH = '/cnpj/v1/{valor}';
const REFUSED = 'CNPJ não encontrado na Receita.';
const GOOD_VALUE = '11222333000181';
const BAD_VALUE = '00000000000000';
const ACCEPTED = 'Aceito pela API.';
const NOT_ANSWERED = 'A API não respondeu.';
const NOT_ANSWERED_BLOCKS =
  'A API não respondeu, e a etapa não conclui sem essa conferência.';
const UNCHECKED = 'Não conferido na API';

type WhenUnavailable = 'allow' | 'block';

function supplierField(whenUnavailable: WhenUnavailable): JsonObject {
  return {
    id: FIELD_ID,
    label: FIELD,
    type: 'text',
    required: true,
    check: {
      connectionId: ERP_CONNECTION.connectionId,
      path: CHECK_PATH,
      message: REFUSED,
      whenUnavailable,
    },
  };
}

/** Início > "Informar o fornecedor" (a tarefa humana que confere o CNPJ numa API) > Fim. */
function supplierDocument(whenUnavailable: WhenUnavailable): JsonObject {
  return draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      {
        id: 'inform',
        type: 'human-task',
        position: { x: 0, y: 120 },
        data: {
          label: STEP,
          role: 'Compras',
          fields: [supplierField(whenUnavailable)],
        },
      },
      endNode({ x: 40, y: 300 }),
    ],
    edges: [
      connect({ source: 'start', target: 'inform' }),
      connect({ source: 'inform', target: 'end' }),
    ],
  });
}

interface SupplierParams {
  readonly page: Page;
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  readonly runs: ProcessRuns;
  readonly whenUnavailable?: WhenUnavailable;
}

/** Inicia o cadastro por um card e abre a decisão da etapa que confere o CNPJ. */
async function openSupplier({
  page,
  board,
  processes,
  runs,
  whenUnavailable = 'allow',
}: SupplierParams): Promise<Locator> {
  const document = supplierDocument(whenUnavailable);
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
  runs.script({ processId: PROCESS_ID, stops: [['inform']] });
  await openBoard(page);
  const section = await openCardProcess({ page, cardTitle: 'Item 1' });
  await startLinkedProcess({ section, binding: `${PROCESS_NAME}, versão 1` });
  return openStepDecision({ page, section, stepName: STEP });
}

function supplierInput(owner: Locator): Locator {
  return owner.getByLabel(FIELD, { exact: true });
}

/** Preenche o CNPJ e sai do campo, que é quando a conferência acontece. */
async function fillSupplier(dialog: Locator, value: string): Promise<void> {
  await supplierInput(dialog).fill(value);
  await supplierInput(dialog).blur();
}

function conclude(dialog: Locator): Locator {
  return dialog.getByRole('button', { name: 'Concluir etapa' });
}

function supplierDecision(runs: ProcessRuns): DecisionRecord | null {
  const task = runs.world.tasks.find(
    (candidate) => candidate.stepName === STEP,
  );
  return task?.decision ?? null;
}

test.describe('conferência por API: construtor', () => {
  test('liga o campo a uma conexão e o leva até a tarefa', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    await openEditor(page);
    await selectNode(page, EXAMPLE_STEP);
    const builder = await openFormBuilder(page, EXAMPLE_STEP);
    await includeNamedField({ builder, type: TEXT_TYPE, name: FIELD });
    await builder.getByLabel(`Conferir o campo ${FIELD} numa API`).check();
    await builder
      .getByLabel(`Conexão que confere o campo ${FIELD}`)
      .selectOption({ label: ERP_CONNECTION.name });
    await builder
      .getByLabel(`Caminho da conferência do campo ${FIELD}`)
      .fill(CHECK_PATH);
    await builder
      .getByLabel(`Mensagem de recusa do campo ${FIELD}`)
      .fill(REFUSED);
    await closeFormBuilder(builder);

    const reopened = await openFormBuilder(page, EXAMPLE_STEP);
    await selectField(reopened, FIELD);
    await expect(
      reopened.getByLabel(`Caminho da conferência do campo ${FIELD}`),
    ).toHaveValue(CHECK_PATH);
    await expect(
      reopened.getByLabel(`Quando a API não responder, no campo ${FIELD}`),
    ).toHaveValue('allow');
    await closeFormBuilder(reopened);

    const { dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });
    await fillSupplier(dialog, GOOD_VALUE);

    await expect(dialog.getByText(ACCEPTED)).toBeVisible();
    expect(runs.world.fieldApi.calls).toEqual([
      { value: GOOD_VALUE, purpose: 'typing' },
    ]);
  });
});

test.describe('conferência por API: tarefa', () => {
  test('mostra a recusa ao sair do campo e conclui com o valor aceito', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    runs.world.fieldApi.refuse(BAD_VALUE);
    const dialog = await openSupplier({ page, board, processes, runs });

    await fillSupplier(dialog, BAD_VALUE);
    await expect(dialog.getByText(REFUSED)).toBeVisible();
    await expect(supplierInput(dialog)).toHaveAttribute('aria-invalid', 'true');

    await fillSupplier(dialog, GOOD_VALUE);
    await expect(dialog.getByText(ACCEPTED)).toBeVisible();
    await expect(dialog.getByText(REFUSED)).toHaveCount(0);
    await conclude(dialog).click();

    await expect(dialog).toBeHidden();
    const decision = supplierDecision(runs);
    expect(decision?.values).toEqual({ [FIELD_ID]: GOOD_VALUE });
    expect(decision?.uncheckedFields).toBeUndefined();
  });

  test('a conclusão recusada mantém a etapa aberta e leva o foco ao campo', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const dialog = await openSupplier({ page, board, processes, runs });
    await fillSupplier(dialog, BAD_VALUE);
    await expect(dialog.getByText(ACCEPTED)).toBeVisible();

    runs.world.fieldApi.refuse(BAD_VALUE);
    await conclude(dialog).click();

    await expect(supplierInput(dialog)).toBeFocused();
    await expect(supplierInput(dialog)).toHaveValue(BAD_VALUE);
    await expect(supplierInput(dialog)).toHaveAttribute('aria-invalid', 'true');
    expect(supplierDecision(runs)).toBeNull();
  });

  test('sem resposta da API, conclui e marca o campo nos dados do processo', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    runs.world.fieldApi.goDown();
    const dialog = await openSupplier({ page, board, processes, runs });
    await fillSupplier(dialog, GOOD_VALUE);
    await expect(dialog.getByText(NOT_ANSWERED)).toBeVisible();

    await conclude(dialog).click();

    await expect(dialog).toBeHidden();
    expect(supplierDecision(runs)?.uncheckedFields).toEqual([FIELD_ID]);
    const section = processSection(
      page.getByRole('dialog', { name: 'Detalhes do card' }),
    );
    await section
      .getByRole('button', { name: 'Dados do processo (1 etapa)' })
      .click();
    const data = section.getByRole('list', { name: 'Dados do processo' });
    await expect(data).toContainText(GOOD_VALUE);
    await expect(data).toContainText(UNCHECKED);
  });

  test('o campo que exige a conferência segura a conclusão até a API voltar', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    runs.world.fieldApi.goDown();
    const dialog = await openSupplier({
      page,
      board,
      processes,
      runs,
      whenUnavailable: 'block',
    });
    await fillSupplier(dialog, GOOD_VALUE);
    await expect(dialog.getByText(NOT_ANSWERED_BLOCKS)).toBeVisible();
    await conclude(dialog).click();
    await expect(dialog.getByRole('alert').first()).toContainText(
      'A API que confere um dos valores não respondeu.',
    );
    expect(supplierDecision(runs)).toBeNull();

    runs.world.fieldApi.comeBack();
    await dialog
      .getByRole('button', { name: `Conferir de novo o campo ${FIELD}` })
      .click();
    await expect(dialog.getByText(ACCEPTED)).toBeVisible();
    await conclude(dialog).click();

    await expect(dialog).toBeHidden();
    expect(supplierDecision(runs)?.uncheckedFields).toBeUndefined();
  });

  test('o limite de conferências pede para esperar e não diz que a API caiu', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    runs.world.fieldApi.limit();
    const dialog = await openSupplier({ page, board, processes, runs });

    await fillSupplier(dialog, GOOD_VALUE);

    await expect(
      dialog.getByText('Muitas conferências seguidas.'),
    ).toBeVisible();
    await expect(dialog.getByText(NOT_ANSWERED)).toHaveCount(0);
  });
});
