import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  openStepDecision,
  startLinkedProcess,
} from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import {
  closeFormBuilder,
  openFormBuilder,
  selectField,
} from './support/form-builder-screen';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './support/process-drafts';
import { openEditor, selectNode } from './support/process-editor-screen';
import type { JsonObject } from './support/process-service/records';
import type { ProcessSeed } from './support/process-service/world';
import { publish } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-count';
const PROCESS_NAME = 'Contagem de estoque';
const STEP_NAME = 'Coletar';
const FIELD_NAME = 'Quantidades';
const ITEMS_FIELD: JsonObject = {
  id: 'f-q',
  label: FIELD_NAME,
  type: 'list',
  itemType: 'number',
  required: true,
};

/** Início > Coletar (a tarefa humana com o campo dado) > Fim. */
function countDocument(field: JsonObject): JsonObject {
  const collect: DraftNode = {
    id: 'collect',
    type: 'human-task',
    position: { x: 0, y: 120 },
    data: { label: STEP_NAME, role: 'Estoque', fields: [field] },
  };
  return draftDocument({
    nodes: [startNode({ x: 40, y: 0 }), collect, endNode({ x: 40, y: 300 })],
    edges: [
      connect({ source: 'start', target: 'collect' }),
      connect({ source: 'collect', target: 'end' }),
    ],
  });
}

/** O processo publicado na versão 1, com a etapa "Coletar" pedindo a lista de quantidades. */
function publishedCount(): ProcessSeed {
  const document = countDocument(ITEMS_FIELD);
  return {
    id: PROCESS_ID,
    name: PROCESS_NAME,
    draft: document,
    versions: [{ document }],
  };
}

/** Os valores que a decisão da etapa levou ao `task`. */
function decidedValues(runs: ProcessRuns): unknown {
  const task = runs.world.tasks.find(
    (candidate) => candidate.stepName === STEP_NAME,
  );
  return task?.decision?.values;
}

test.describe('processos: lista de valores', () => {
  test('o editor troca o campo para lista de valores de números e publica com o tipo dos itens', async ({
    page,
    processes,
  }) => {
    processes.seed({
      id: PROCESS_ID,
      name: PROCESS_NAME,
      draft: countDocument({
        id: 'f-q',
        label: FIELD_NAME,
        type: 'text',
        required: true,
      }),
    });
    await openEditor(page, {
      address: `/processos?processo=${PROCESS_ID}`,
      block: STEP_NAME,
    });
    await selectNode(page, STEP_NAME);
    const builder = await openFormBuilder(page, STEP_NAME);
    await selectField(builder, FIELD_NAME);

    await builder
      .getByLabel(`Tipo do campo ${FIELD_NAME}`)
      .selectOption({ label: 'Lista de valores' });
    const itemType = builder.getByLabel(
      `Tipo dos itens do campo ${FIELD_NAME}`,
    );
    await expect(itemType).toHaveValue('text');
    await itemType.selectOption({ label: 'Itens: Número' });
    await closeFormBuilder(builder);
    await publish(page, 1);

    const published = processes.find(PROCESS_ID)?.versions[0]?.document;
    const fields = JSON.stringify(published);
    expect(fields).toContain('"type":"list"');
    expect(fields).toContain('"itemType":"number"');
  });

  test('decide a tarefa com vários itens, sem a linha em branco, e o cartão mostra a lista nos dados do processo', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(publishedCount());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PROCESS_ID },
    });
    runs.script({
      processId: PROCESS_ID,
      stops: [[{ step: 'collect', initialValues: { 'f-q': ['5'] } }]],
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 1' });
    await startLinkedProcess({ section, binding: `${PROCESS_NAME}, versão 1` });

    const decision = await openStepDecision({
      page,
      section,
      stepName: STEP_NAME,
    });
    await expect(decision.getByLabel(`${FIELD_NAME}, item 1`)).toHaveValue('5');
    const addItem = decision.getByRole('button', { name: 'Acrescentar item' });
    await addItem.click();
    await decision.getByLabel(`${FIELD_NAME}, item 2`).fill('7.5');
    await addItem.click();
    await expect(decision.getByLabel(`${FIELD_NAME}, item 3`)).toHaveValue('');
    await decision.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect(decision).toBeHidden();

    expect(decidedValues(runs)).toEqual({ 'f-q': [5, 7.5] });
    await section
      .getByRole('button', { name: 'Dados do processo (1 etapa)' })
      .click();
    const data = section.getByRole('list', { name: 'Dados do processo' });
    await expect(data.getByText(FIELD_NAME, { exact: true })).toBeVisible();
    await expect(data.getByText('5, 7.5', { exact: true })).toBeVisible();
  });
});
