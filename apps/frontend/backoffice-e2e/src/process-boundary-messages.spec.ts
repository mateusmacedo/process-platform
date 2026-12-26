import { expect, type Page } from '@playwright/test';

import {
  type BoundariesFixtures,
  type BoundarySample,
  CANCEL_MESSAGE,
  CLOSE_ID,
  COMMENT_MESSAGE,
  HALT_SIGNAL,
  pathOf,
  REVIEW,
  REVIEW_STEP,
  startBoundariesRun,
} from './support/process-boundaries';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { openBlock } from './support/process-editor-screen';
import {
  EVENT_STEP,
  processWithEvents,
  withStepKind,
} from './support/process-events';
import { dialog, publish, saveDraft } from './support/process-workspace-screen';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const REGISTERED =
  'Mensagem registrada. A etapa segue quando o processo aplicar a mensagem.';
const CANCELLED: BoundarySample = {
  id: 'cancelled',
  name: 'Cliente cancelou',
  interrupting: true,
  definition: { type: 'message', messageRef: 'm-cancel' },
  leadsTo: 'Encerrar o pedido',
};
const COMMENTED: BoundarySample = {
  id: 'commented',
  name: 'Cliente comentou',
  interrupting: false,
  definition: { type: 'message', messageRef: 'm-comment' },
  leadsTo: 'Responder o cliente',
};
const HALTED: BoundarySample = {
  id: 'halted',
  name: 'Loja parou',
  interrupting: true,
  definition: { type: 'signal', signalRef: 's-halt' },
  leadsTo: 'Guardar o pedido',
};

/** A análise em curso com uma pessoa e a borda presa a ela. */
function startReview(
  fixtures: BoundariesFixtures,
  boundary: BoundarySample,
): string {
  const next = boundary.interrupting ? pathOf(boundary) : CLOSE_ID;
  return startBoundariesRun(fixtures, {
    activity: REVIEW,
    boundaries: [boundary],
    stops: [[REVIEW.id], [next]],
  });
}

/** Registra a mensagem pelo painel da análise, na página da execução. */
async function registerMessage(page: Page, name: string): Promise<void> {
  const panel = await openCurrentStep({ page, step: REVIEW_STEP });
  await panel
    .getByRole('button', { name: `Registrar mensagem ${name}` })
    .click();
  await dialog(page, 'Registrar mensagem')
    .getByRole('button', { name: 'Registrar mensagem' })
    .click();
  await expect(page.getByText(REGISTERED)).toBeVisible();
}

test.describe('processos: mensagem na borda, no editor', () => {
  test('a mensagem na borda da tarefa de uma pessoa abre um caminho a mais, e a versão publica', async ({
    page,
    processes,
  }) => {
    const seed = processWithEvents({
      messages: [{ id: 'm-comment', name: COMMENT_MESSAGE }],
    });
    processes.seed(withStepKind({ seed, kind: 'human-task' }));
    const panel = await openBlock({ page, label: EVENT_STEP.name });
    await panel
      .getByRole('button', { name: 'Adicionar evento de borda' })
      .click();
    await panel.getByRole('button', { name: 'Adicionar mensagem' }).click();
    await panel
      .getByRole('combobox', { name: 'Mensagem 1', exact: true })
      .selectOption({ label: COMMENT_MESSAGE });
    await panel.getByLabel(/^Interrompe a atividade/).uncheck();
    await saveDraft(page);

    const draft = processes.draftText(MAIN_PROCESS_ID);
    expect(draft).toContain('"messageRef":"m-comment"');
    expect(draft).toContain('"interrupting":false');
    await publish(page, 1);
  });
});

test.describe('processos: mensagem e sinal na borda, na execução', () => {
  test('o cancelamento do cliente interrompe a análise da pessoa, e a execução segue pelo caminho da borda', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReview({ board, processes, runs }, CANCELLED);
    await openRun(page, runId);

    await registerMessage(page, CANCEL_MESSAGE);

    await expectCurrentStep({ page, step: CANCELLED.leadsTo });
    const timeline = await openRunTimeline(page);
    await expect(timeline).toContainText(
      `Mensagem "${CANCEL_MESSAGE}" capturada pela borda "${CANCELLED.name}" na etapa "${REVIEW_STEP}", interrompendo a atividade`,
    );
    await expect(timeline).toContainText(
      'Etapa interrompida por um evento de borda ou pelo prazo',
    );
  });

  test('a mensagem que não interrompe deixa a análise em curso e continua sendo esperada', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReview({ board, processes, runs }, COMMENTED);
    await openRun(page, runId);

    await registerMessage(page, COMMENT_MESSAGE);

    const panel = await openCurrentStep({ page, step: REVIEW_STEP });
    await expect(panel.getByRole('region', { name: 'Mensagem' })).toContainText(
      `Aguarda a mensagem "${COMMENT_MESSAGE}" pela borda "${COMMENTED.name}"`,
    );
    await expect(await openRunTimeline(page)).toContainText(
      `Mensagem "${COMMENT_MESSAGE}" capturada pela borda "${COMMENTED.name}" na etapa "${REVIEW_STEP}", sem interromper a atividade`,
    );
  });

  test('o sinal que interrompe diz o nome dele e a borda que o capturou', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReview({ board, processes, runs }, HALTED);
    runs.boundaries.catchSignal({
      runId,
      step: REVIEW.id,
      boundary: HALTED.id,
      signalName: HALT_SIGNAL,
    });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: HALTED.leadsTo });

    await expect(await openRunTimeline(page)).toContainText(
      `Sinal "${HALT_SIGNAL}" capturado pela borda "${HALTED.name}" na etapa "${REVIEW_STEP}", interrompendo a atividade`,
    );
  });
});
