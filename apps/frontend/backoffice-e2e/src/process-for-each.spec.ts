import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  completeStep,
  decisionDialog,
  openCardProcess,
  runStep,
  startLinkedProcess,
} from './support/card-process-screen';
import {
  closeFormBuilder,
  includeButton,
  includeField,
  openFormBuilder,
} from './support/form-builder-screen';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './support/process-drafts';
import { openEditor, properties } from './support/process-editor-screen';
import type { JsonObject } from './support/process-service/records';
import { saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-inventory';
const PROCESS_NAME = 'Conferência de volumes';
const LIST_STEP = 'Listar volumes';
const FOR_EACH_STEP = 'Conferir volume';
const VOLUMES = ['Caixa A', 'Caixa B', 'Caixa C'];
const WEIGHT = 'Peso';
const DECIDE = 'Decidir a etapa';

const LIST_NODE: DraftNode = {
  id: 'listar',
  type: 'human-task',
  position: { x: 0, y: 120 },
  data: {
    label: LIST_STEP,
    role: 'Estoque',
    fields: [
      {
        id: 'f-volumes',
        label: 'Volumes',
        type: 'list',
        itemType: 'text',
        required: true,
      },
    ],
  },
};

const FOR_EACH_NODE: DraftNode = {
  id: 'conferir',
  type: 'for-each',
  position: { x: 0, y: 300 },
  data: {
    label: FOR_EACH_STEP,
    source: 'etapas.listar_volumes.volumes',
    maxConcurrency: 2,
    fields: [{ id: 'f-peso', label: WEIGHT, type: 'number', required: false }],
  },
};

/** Início > Listar volumes (a lista de valores) > Fim, ainda sem o "para cada". */
function listOnlyDocument(): JsonObject {
  return draftDocument({
    nodes: [startNode({ x: 40, y: 0 }), LIST_NODE, endNode({ x: 40, y: 300 })],
    edges: [
      connect({ source: 'start', target: 'listar' }),
      connect({ source: 'listar', target: 'end' }),
    ],
  });
}

/** Início > Listar volumes > Conferir volume (um item por volume, dois de cada vez) > Fim. */
function forEachDocument(): JsonObject {
  return draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      LIST_NODE,
      FOR_EACH_NODE,
      endNode({ x: 40, y: 480 }),
    ],
    edges: [
      connect({ source: 'start', target: 'listar' }),
      connect({ source: 'listar', target: 'conferir' }),
      connect({ source: 'conferir', target: 'end' }),
    ],
  });
}

/** A etapa em curso do item, na seção "Processo" do cartão, pelo texto do item ("Item 1: Caixa A"). */
function itemStep(section: Locator, item: string): Locator {
  return runStep({ section, name: FOR_EACH_STEP }).filter({ hasText: item });
}

interface ItemDecision {
  readonly page: Page;
  readonly section: Locator;
  readonly item: string;
  /** O peso conferido; sem ele, o item termina sem o campo. */
  readonly weight?: string;
}

/** Decide o item pela janela da etapa, que diz qual item é. */
async function decideItem({ page, section, item, weight }: ItemDecision) {
  await itemStep(section, item).getByRole('button', { name: DECIDE }).click();
  const dialog = decisionDialog({ page, stepName: FOR_EACH_STEP });
  await expect(dialog.getByText(item, { exact: true })).toBeVisible();
  if (weight !== undefined) {
    await dialog.getByLabel(WEIGHT).fill(weight);
  }
  await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
  await expect(dialog).toBeHidden();
}

test.describe('processos: para cada', () => {
  test('põe o "Para cada" na conexão, com a lista de uma etapa anterior, o teto e o resultado sem lista', async ({
    page,
    processes,
  }) => {
    processes.seed({
      id: PROCESS_ID,
      name: PROCESS_NAME,
      draft: listOnlyDocument(),
    });
    await openEditor(page, {
      address: `/processos?processo=${PROCESS_ID}`,
      block: LIST_STEP,
    });

    await page
      .getByLabel(`Inserir bloco na conexão de ${LIST_STEP} para Fim`)
      .click();
    await page
      .getByRole('dialog', { name: 'Inserir bloco na conexão' })
      .getByRole('button', { name: /^Para cada/ })
      .click();
    const panel = properties(page);
    await panel
      .getByLabel('Lista de origem')
      .selectOption({ label: `${LIST_STEP}: Volumes` });
    const ceiling = panel.getByLabel('Itens ao mesmo tempo');
    await expect(ceiling).toHaveValue('1');
    await ceiling.fill('2');
    const builder = await openFormBuilder(page, 'Para cada');
    await expect(includeButton(builder, 'Lista de valores')).toHaveCount(0);
    await includeField(builder, 'Texto curto');
    const fieldType = builder.getByLabel('Tipo do campo Campo 1');
    await expect(
      fieldType.getByRole('option', { name: 'Lista de valores' }),
    ).toHaveCount(0);
    await fieldType.selectOption({ label: 'Número' });
    await closeFormBuilder(builder);
    await saveDraft(page);

    const draft = processes.draftText(PROCESS_ID);
    expect(draft).toContain('"source":"etapas.listar_volumes.volumes"');
    expect(draft).toContain('"maxConcurrency":2');
    expect(draft).toContain('"key":"listar_volumes"');
  });

  test('abre no máximo dois itens, abre o terceiro quando um termina e deixa a lista do resultado nos dados do cartão', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const document = forEachDocument();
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
    runs.script({
      processId: PROCESS_ID,
      stops: [
        [{ step: 'listar', initialValues: { 'f-volumes': VOLUMES } }],
        [{ step: 'conferir', items: VOLUMES }],
      ],
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 1' });
    await startLinkedProcess({ section, binding: `${PROCESS_NAME}, versão 1` });
    await completeStep({ page, section, stepName: LIST_STEP });

    await expect(itemStep(section, 'Item 1: Caixa A')).toHaveCount(1);
    await expect(itemStep(section, 'Item 2: Caixa B')).toHaveCount(1);
    await expect(itemStep(section, 'Item 3: Caixa C')).toHaveCount(0);

    await decideItem({ page, section, item: 'Item 1: Caixa A', weight: '10' });
    await expect(itemStep(section, 'Item 3: Caixa C')).toHaveCount(1);
    await expect(itemStep(section, 'Item 1: Caixa A')).toHaveCount(0);
    await expect(
      runStep({ section, name: FOR_EACH_STEP }).getByRole('button', {
        name: DECIDE,
      }),
    ).toHaveCount(2);

    await decideItem({ page, section, item: 'Item 2: Caixa B' });
    await decideItem({ page, section, item: 'Item 3: Caixa C', weight: '7' });

    await section
      .getByRole('button', { name: 'Dados do processo (2 etapas)' })
      .click();
    const data = section.getByRole('list', { name: 'Dados do processo' });
    await expect(data.getByText(WEIGHT, { exact: true })).toBeVisible();
    await expect(data.getByText('10, —, 7', { exact: true })).toBeVisible();
    await expect(
      data.getByText('Caixa A, Caixa B, Caixa C', { exact: true }),
    ).toBeVisible();
  });
});
