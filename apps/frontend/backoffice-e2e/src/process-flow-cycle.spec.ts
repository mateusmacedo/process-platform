import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import { openCardProcess } from './support/card-process-screen';
import {
  ACTIVITY_CARD_ID,
  seedActivityRun,
  startActivityRun,
} from './support/process-activity';
import {
  connect,
  type DraftParams,
  draftDocument,
  endNode,
  processWithDraft,
  startNode,
} from './support/process-drafts';
import { openEditor, toolbar } from './support/process-editor-screen';
import { cycleStoppedSimulation } from './support/process-service/simulation-answers';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-rework';
const PROCESS_NAME = 'Retrabalho';
const FIX = 'Corrigir';
const BACK = { step: 'back', name: 'Voltar' };
const STOPPED = `O ciclo passou 100 vezes por "${BACK.name}" sem seguir adiante.`;

/** Início > Voltar > Corrigir > Ficou bom? (Sim: Fim; Não: de volta à Convergência "Voltar"). */
function reworkThroughAMerge(): DraftParams {
  return {
    nodes: [
      startNode({ x: 40, y: 0 }),
      {
        id: BACK.step,
        type: 'merge',
        position: { x: 20, y: 100 },
        data: { label: BACK.name },
      },
      {
        id: 'fix',
        type: 'human-task',
        position: { x: 0, y: 220 },
        data: { label: FIX, role: 'Qualidade' },
      },
      {
        id: 'check',
        type: 'decision',
        position: { x: 20, y: 380 },
        data: {
          label: 'Ficou bom?',
          branches: [
            { id: 'sim', label: 'Sim' },
            { id: 'nao', label: 'Não' },
          ],
        },
      },
      endNode({ x: 40, y: 560 }),
    ],
    edges: [
      connect({ source: 'start', target: BACK.step }),
      connect({ source: BACK.step, target: 'fix' }),
      connect({ source: 'fix', target: 'check' }),
      connect({ source: 'check', target: 'end', sourceHandle: 'sim' }),
      connect({ source: 'check', target: BACK.step, sourceHandle: 'nao' }),
    ],
  };
}

test.describe('processos: ciclo sem Laço', () => {
  test('a simulação diz que o ciclo parou depois do máximo de voltas', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithDraft({
        id: PROCESS_ID,
        name: PROCESS_NAME,
        draft: reworkThroughAMerge(),
      }),
    );
    processes.answerSimulation(cycleStoppedSimulation(BACK, 100));
    await openEditor(page, {
      address: `/processos?processo=${PROCESS_ID}`,
      block: FIX,
    });

    await toolbar(page).getByRole('button', { name: 'Simular' }).click();

    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(
      `${BACK.name}: ciclo parado depois de 100 passagens; na execução, abre uma intervenção.`,
    );
    await expect(
      simulation.getByText('o ciclo passou de 100 voltas e parou aqui.'),
    ).toBeVisible();
  });

  test('o diagrama da execução conta as passagens na Convergência', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const document = draftDocument(reworkThroughAMerge());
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
    const loopProgress = { [BACK.step]: { done: 2, total: 100 } };
    runs.script({
      processId: PROCESS_ID,
      stops: [[{ step: 'fix', loopProgress }]],
    });
    runs.startOnCard({ cardId: 'item-4', bindingKey: PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 4' });

    await section
      .getByRole('link', { name: 'Ver diagrama da execução' })
      .click();

    await expectCurrentStep({ page, step: FIX });
    await expect(
      runDiagram(page).getByText('2 de 100 passagens'),
    ).toBeVisible();
  });

  test('a pessoa manda continuar o ciclo que passou do máximo de voltas', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    seedActivityRun({ board, processes, runs });
    const { runId, activationId } = startActivityRun({ runs });
    const incident = runs.stopCycle({
      runId,
      activationId,
      step: BACK.step,
      stepName: BACK.name,
    });
    await page.goto('/processos/intervencoes');
    await expect(
      page.getByRole('table', { name: 'Intervenções abertas' }),
    ).toContainText(STOPPED);

    await page
      .getByRole('button', { name: `Resolver a intervenção de ${BACK.name}` })
      .click();
    const window = page.getByRole('dialog', { name: `Resolver: ${BACK.name}` });
    await expect(window).toContainText('A contagem de voltas recomeça');
    await window.getByRole('button', { name: 'Continuar ciclo' }).click();

    await expect(page.getByText(/^Resolução registrada\./)).toBeVisible();
    expect(
      runs.incidentById({ runId, incidentId: incident.incidentId }).state,
    ).toBe('resolved');
    expect(runs.openStepNames(ACTIVITY_CARD_ID)).not.toContain(BACK.name);
  });
});
