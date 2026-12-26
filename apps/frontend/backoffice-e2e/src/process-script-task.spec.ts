import { expect, type Locator, type Page } from '@playwright/test';

import type { BoardWorld } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import type { ProcessRuns } from './support/execution/process-runs';
import {
  closeFormBuilder,
  includeNamedField,
  openFormBuilder,
} from './support/form-builder-screen';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './support/process-drafts';
import {
  openEditor,
  properties,
  selectNode,
} from './support/process-editor-screen';
import type { JsonObject } from './support/process-service/records';
import type { ProcessWorld } from './support/process-service/world';
import { saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-script';
const SCRIPT_ID = 'calculate';
const SCRIPT_STEP = 'Calcular o total';
const CHECK_ID = 'check';
const CHECK_STEP = 'Conferir o total';
const EDITOR_ADDRESS = `/processos?processo=${PROCESS_ID}`;
const SCRIPT = '{"total": etapas.pedido.valor * 1.1}';
const CARD_ID = 'item-4';
const MISSING_VALUE = 'O dado "valor" não existe.';

interface SavedNode {
  readonly id: string;
  readonly data: JsonObject;
}

interface SavedGraph {
  readonly nodes: readonly SavedNode[];
}

/** O rascunho gravado, no formato do editor, só com o que o teste lê. */
interface SavedDraft {
  readonly graph: SavedGraph;
}

function savedScript(processes: ProcessWorld): JsonObject | undefined {
  const draft = JSON.parse(processes.draftText(PROCESS_ID)) as SavedDraft;
  return draft.graph.nodes.find((node) => node.id === SCRIPT_ID)?.data;
}

interface ScriptSeeding {
  readonly processes: ProcessWorld;
  readonly data?: JsonObject;
}

/** Início > "Calcular o total" (Script) > "Conferir o total" > Fim, publicado na versão 1. */
function seedScriptProcess({ processes, data = {} }: ScriptSeeding): void {
  const script: DraftNode = {
    id: SCRIPT_ID,
    type: 'script-task',
    position: { x: 0, y: 120 },
    data: { label: SCRIPT_STEP, ...data },
  };
  const document = draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      script,
      {
        id: CHECK_ID,
        type: 'task',
        position: { x: 0, y: 260 },
        data: { label: CHECK_STEP },
      },
      endNode({ x: 40, y: 400 }),
    ],
    edges: [
      connect({ source: 'start', target: SCRIPT_ID }),
      connect({ source: SCRIPT_ID, target: CHECK_ID }),
      connect({ source: CHECK_ID, target: 'end' }),
    ],
  });
  processes.seed({
    id: PROCESS_ID,
    name: 'Pedido com cálculo',
    draft: document,
    versions: [{ document }],
  });
}

async function openScript(page: Page): Promise<Locator> {
  await openEditor(page, { address: EDITOR_ADDRESS, block: SCRIPT_STEP });
  await selectNode(page, SCRIPT_STEP);
  return properties(page);
}

interface StoppedRunSeeding {
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  readonly runs: ProcessRuns;
}

/** Uma execução parada no script, que não achou um dado; devolve o id dela. */
function seedStoppedRun({ board, processes, runs }: StoppedRunSeeding): string {
  seedScriptProcess({
    processes,
    data: {
      script: SCRIPT,
      scriptFormat: 'text/x-cel',
      fields: [{ id: 'total', key: 'total', label: 'Total', type: 'number' }],
    },
  });
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: PROCESS_ID },
  });
  runs.script({
    processId: PROCESS_ID,
    stops: [[{ step: SCRIPT_ID, wait: { kind: 'signal' } }], [CHECK_ID]],
  });
  const runId = runs.startOnCard({ cardId: CARD_ID, bindingKey: PROCESS_ID });
  const activationId = runs.activationIdOf({ runId, stepName: SCRIPT_STEP });
  runs.stopScript({ runId, activationId, reason: MISSING_VALUE });
  return runId;
}

test.describe('processos: Script', () => {
  test('declara o resultado, escreve o script e reabre os dois', async ({
    page,
    processes,
  }) => {
    seedScriptProcess({ processes });
    const panel = await openScript(page);
    await expect(panel).toContainText('Nenhum resultado');

    const builder = await openFormBuilder(page, SCRIPT_STEP);
    await includeNamedField({ builder, type: 'Número', name: 'Total' });
    await expect(
      builder.getByLabel('Campo Total obrigatório', { exact: true }),
    ).toHaveCount(0);
    await closeFormBuilder(builder);
    await expect(panel).toContainText('{"total": …}');
    await panel.getByRole('textbox', { name: 'Script' }).fill(SCRIPT);

    await saveDraft(page);
    await expect
      .poll(() => savedScript(processes))
      .toMatchObject({
        script: SCRIPT,
        scriptFormat: 'text/x-cel',
        fields: [{ label: 'Total', type: 'number' }],
      });
    const reopened = await openScript(page);
    await expect(reopened.getByRole('textbox', { name: 'Script' })).toHaveValue(
      SCRIPT,
    );
  });

  test('mostra no campo do script o que a validação aponta', async ({
    page,
    processes,
  }) => {
    const message = `${SCRIPT_STEP}: o script não devolve "total", que o bloco declara nos resultados.`;
    processes.answerValidation(() => ({
      issues: [
        {
          key: `script-result-missing:${SCRIPT_ID}`,
          code: 'script-result-missing',
          severity: 'error',
          message,
          nodeId: SCRIPT_ID,
          field: 'script',
        },
      ],
      levels: [],
    }));
    seedScriptProcess({ processes, data: { script: '{"soma": 1.0}' } });

    const panel = await openScript(page);

    await expect(
      panel.getByRole('textbox', { name: 'Script' }),
    ).toHaveAccessibleDescription(new RegExp(message));
  });

  test('a etapa cujo script falhou segue com o resultado que a pessoa informa', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = seedStoppedRun({ board, processes, runs });
    await page.goto('/processos/intervencoes');
    await expect(
      page.getByRole('table', { name: 'Intervenções abertas' }),
    ).toContainText(`O script da etapa falhou. ${MISSING_VALUE}`);

    await page
      .getByRole('button', { name: `Resolver a intervenção de ${SCRIPT_STEP}` })
      .click();
    const dialog = page.getByRole('dialog', {
      name: `Resolver: ${SCRIPT_STEP}`,
    });
    await dialog
      .getByLabel('O que fazer')
      .selectOption({ label: 'Confirmar o resultado' });
    await expect(dialog).toContainText('no lugar do que o script devolveria');
    await dialog.getByLabel('Total').fill('1500');
    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(page.getByText(/^Resolução registrada\./)).toBeVisible();
    expect(runs.world.run(runId).data[SCRIPT_ID]?.values).toEqual({
      total: 1500,
    });
    expect(runs.openStepNames(CARD_ID)).toEqual([CHECK_STEP]);
  });
});
