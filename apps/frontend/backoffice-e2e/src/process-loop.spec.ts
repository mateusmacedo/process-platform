import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import { openCardProcess } from './support/card-process-screen';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  connect,
  type DraftNode,
  type DraftParams,
  draftDocument,
  endNode,
  processWithDraft,
  startNode,
} from './support/process-drafts';
import {
  edge,
  issueStatus,
  openEditor,
  port,
  properties,
  toolbar,
} from './support/process-editor-screen';
import { loopPassSimulation } from './support/process-service/simulation-answers';
import { undeclaredLoop } from './support/process-service/validation-answers';
import { saveDraft } from './support/process-workspace-screen';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-rework';
const PROCESS_NAME = 'Retrabalho';
const EDITOR_ADDRESS = `/processos?processo=${PROCESS_ID}`;
const FIX = 'Corrigir';
const LOOP = 'De novo?';
const CYCLE_EDGE = 'check-nao-fix';
const CYCLE_PROBLEM =
  'Ficou bom?: a conexão para "Corrigir" fecha um ciclo sem um Laço. A volta entra por uma Convergência ou por um Laço.';

const FIX_NODE: DraftNode = {
  id: 'fix',
  type: 'human-task',
  position: { x: 0, y: 120 },
  data: { label: FIX, role: 'Qualidade' },
};

/** Início > Corrigir > Ficou bom? (Sim: Fim; Não: de volta a Corrigir), o ciclo sem Laço. */
function cycleWithoutLoop(): DraftParams {
  return {
    nodes: [
      startNode({ x: 40, y: 0 }),
      FIX_NODE,
      {
        id: 'check',
        type: 'decision',
        position: { x: 20, y: 300 },
        data: {
          label: 'Ficou bom?',
          branches: [
            { id: 'sim', label: 'Sim' },
            { id: 'nao', label: 'Não' },
          ],
        },
      },
      endNode({ x: 40, y: 480 }),
    ],
    edges: [
      connect({ source: 'start', target: 'fix' }),
      connect({ source: 'fix', target: 'check' }),
      connect({ source: 'check', target: 'end', sourceHandle: 'sim' }),
      connect({ source: 'check', target: 'fix', sourceHandle: 'nao' }),
    ],
  };
}

/** Início > Corrigir > De novo? (Repetir: de volta a Corrigir; Limite atingido: Fim), com três passagens. */
function reworkWithLoop(): DraftParams {
  return {
    nodes: [
      startNode({ x: 40, y: 0 }),
      FIX_NODE,
      {
        id: 'again',
        type: 'loop',
        position: { x: 20, y: 300 },
        data: { label: LOOP, maxPasses: 3 },
      },
      endNode({ x: 40, y: 480 }),
    ],
    edges: [
      connect({ source: 'start', target: 'fix' }),
      connect({ source: 'fix', target: 'again' }),
      connect({ source: 'again', target: 'fix', sourceHandle: 'next' }),
      connect({ source: 'again', target: 'end', sourceHandle: 'exhausted' }),
    ],
  };
}

test.describe('processos: Laço', () => {
  test('põe o Laço no editor, com o máximo de passagens e as saídas Repetir e Limite atingido', async ({
    page,
    processes,
  }) => {
    await openEditor(page);

    await page.getByRole('button', { name: 'Inserir Laço' }).click();
    const passes = properties(page).getByLabel('Máximo de passagens');
    await expect(passes).toHaveValue('3');
    await passes.fill('5');

    await expect(port(page, 'Entrada de Laço')).toHaveCount(1);
    await expect(port(page, 'Saída Repetir de Laço')).toHaveCount(1);
    await expect(port(page, 'Saída Limite atingido de Laço')).toHaveCount(1);
    await saveDraft(page);
    await expect
      .poll(() => processes.draftText(MAIN_PROCESS_ID))
      .toContain('"maxPasses":5');
  });

  test('aponta a conexão que fecha um ciclo sem Laço, como a validação do processo devolve', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({
        id: PROCESS_ID,
        name: PROCESS_NAME,
        draft: cycleWithoutLoop(),
      }),
    );
    processes.answerValidation(
      undeclaredLoop({ edgeId: CYCLE_EDGE, message: CYCLE_PROBLEM }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: FIX });

    await expect(issueStatus(page)).toContainText('1 erro');
    await expect(
      edge(
        page,
        `Conexão de Ficou bom? para Corrigir, Não. Problema: ${CYCLE_PROBLEM}`,
      ),
    ).toHaveClass(/process-edge--invalid/);
    await properties(page).getByRole('button', { name: CYCLE_PROBLEM }).click();
    await expect(properties(page).getByText(CYCLE_PROBLEM)).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Publicar versão' }),
    ).toBeDisabled();
  });

  test('a simulação diz a passagem pelo Laço e mostra o andamento dele no diagrama', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({
        id: PROCESS_ID,
        name: PROCESS_NAME,
        draft: reworkWithLoop(),
      }),
    );
    processes.answerSimulation(
      loopPassSimulation({
        loop: { step: 'again', name: LOOP },
        step: { step: 'fix', name: FIX, kind: 'human-task' },
        pass: 2,
        maxPasses: 3,
      }),
    );
    await openEditor(page, { address: EDITOR_ADDRESS, block: FIX });

    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(`${LOOP}: passagem 2 de 3, segue por Repetir.`);
    await expect(simulation.getByText('2 de 3 passagens')).toBeVisible();
  });

  test('o diagrama da execução mostra o andamento do Laço junto da etapa atual', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const document = draftDocument(reworkWithLoop());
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
        [{ step: 'fix', loopProgress: { again: { done: 1, total: 3 } } }],
      ],
    });
    runs.startOnCard({ cardId: 'item-4', bindingKey: PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 4' });

    await section
      .getByRole('link', { name: 'Ver diagrama da execução' })
      .click();

    await expectCurrentStep({ page, step: FIX });
    await expect(runDiagram(page).getByText('1 de 3 passagens')).toBeVisible();
  });
});
