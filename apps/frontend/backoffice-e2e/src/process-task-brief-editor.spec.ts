import { expect, type Locator, type Page } from '@playwright/test';

import {
  connect,
  endNode,
  processWithDraft,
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

const PROCESS_ID = 'process-brief';
const STEP_ID = 'review';
const STEP = 'Revisar o pedido';
const EDITOR_ADDRESS = `/processos?processo=${PROCESS_ID}`;
const CALCULATE = 'Calcular por expressão';
const CALCULATED_SUBJECT = "'Compra de ' + etapas.pedido.item";
const CALCULATED_PRIORITY = 'etapas.pedido.valor > 10000 ? 1 : 5';
const TEXT = "Caixa d'água\nem C:\\notas";

/** O texto como a expressão gravada: a aspa, a quebra de linha e a barra escapadas. */
const TEXT_EXPRESSION = String.raw`'Caixa d\'água\nem C:\\notas'`;

type StepKind = 'human-task' | 'approval';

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

/** O assunto e a prioridade gravados no bloco. */
function savedBrief(processes: ProcessWorld): readonly unknown[] {
  const draft = JSON.parse(processes.draftText(PROCESS_ID)) as SavedDraft;
  const step = draft.graph.nodes.find((node) => node.id === STEP_ID);
  return [step?.data.subject, step?.data.priority];
}

function seedStep(processes: ProcessWorld, type: StepKind): void {
  processes.seed(
    processWithDraft({
      id: PROCESS_ID,
      name: 'Pedido com assunto',
      draft: {
        nodes: [
          startNode({ x: 40, y: 0 }),
          {
            id: STEP_ID,
            type,
            position: { x: 0, y: 120 },
            data: { label: STEP },
          },
          endNode({ x: 40, y: 300 }),
        ],
        edges: [connect({ source: 'start', target: STEP_ID })],
      },
    }),
  );
}

async function openStep(page: Page): Promise<Locator> {
  await openEditor(page, { address: EDITOR_ADDRESS, block: STEP });
  await selectNode(page, STEP);
  return properties(page);
}

test.describe('Assunto e prioridade no editor', () => {
  for (const type of ['human-task', 'approval'] as const) {
    test(`grava o assunto em texto e a prioridade em nível, e os reabre assim (${type})`, async ({
      page,
      processes,
    }) => {
      seedStep(processes, type);
      const panel = await openStep(page);

      await panel.getByLabel('Texto do assunto').fill(TEXT);
      await panel
        .getByLabel('Prioridade', { exact: true })
        .selectOption({ label: '1' });

      await saveDraft(page);
      await expect
        .poll(() => savedBrief(processes))
        .toEqual([TEXT_EXPRESSION, '1']);

      const reopened = await openStep(page);
      await expect(reopened.getByLabel('Texto do assunto')).toHaveValue(TEXT);
      await expect(
        reopened.getByLabel('Prioridade', { exact: true }),
      ).toHaveValue('1');
    });
  }

  test('grava o assunto e a prioridade calculados, e os reabre como expressão', async ({
    page,
    processes,
  }) => {
    seedStep(processes, 'human-task');
    const panel = await openStep(page);

    await panel
      .getByLabel('Assunto', { exact: true })
      .selectOption({ label: CALCULATE });
    await panel.getByLabel('Expressão do assunto').fill(CALCULATED_SUBJECT);
    await panel
      .getByLabel('Prioridade', { exact: true })
      .selectOption({ label: CALCULATE });
    await panel.getByLabel('Expressão da prioridade').fill(CALCULATED_PRIORITY);

    await saveDraft(page);
    await expect
      .poll(() => savedBrief(processes))
      .toEqual([CALCULATED_SUBJECT, CALCULATED_PRIORITY]);

    const reopened = await openStep(page);
    await expect(reopened.getByLabel('Expressão do assunto')).toHaveValue(
      CALCULATED_SUBJECT,
    );
    await expect(reopened.getByLabel('Expressão da prioridade')).toHaveValue(
      CALCULATED_PRIORITY,
    );
  });
});
