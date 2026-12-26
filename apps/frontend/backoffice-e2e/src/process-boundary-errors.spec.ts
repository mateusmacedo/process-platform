import { expect } from '@playwright/test';

import type { ProcessRuns } from './support/execution/process-runs';
import {
  type BoundariesFixtures,
  type BoundarySample,
  CLOSE_ID,
  pathOf,
  RESERVE,
  RESERVE_STEP,
  REVIEW,
  REVIEW_STEP,
  STOCK_CODE,
  startBoundariesRun,
} from './support/process-boundaries';
import { openBlock } from './support/process-editor-screen';
import {
  EVENT_STEP,
  processWithEvents,
  withStepKind,
} from './support/process-events';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import { expectCurrentStep } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

/** Um código que nenhum erro declarado na amostra tem. */
const OTHER_CODE = 'http_server_error';
const STOCK: BoundarySample = {
  id: 'stock',
  name: 'Faltou estoque',
  interrupting: true,
  definition: { type: 'error', errorRef: 'e-stock' },
  leadsTo: 'Comprar o estoque',
};
const BROKEN: BoundarySample = {
  id: 'broken',
  name: 'Erro técnico',
  interrupting: true,
  leadsTo: 'Reservar à mão',
};
const LEGAL: BoundarySample = {
  id: 'legal',
  name: 'Precisa do jurídico',
  interrupting: false,
  definition: { type: 'escalation' },
  leadsTo: 'Consultar o jurídico',
};

/** A reserva em curso no worker, com a borda do erro declarado e a que aceita qualquer um; a execução vai a `next`. */
function startReservation(
  fixtures: BoundariesFixtures,
  next: BoundarySample,
): string {
  return startBoundariesRun(fixtures, {
    activity: RESERVE,
    boundaries: [BROKEN, STOCK],
    stops: [[{ step: RESERVE.id, wait: { kind: 'activity' } }], [pathOf(next)]],
  });
}

interface FailedReservation {
  readonly runs: ProcessRuns;
  readonly runId: string;
  readonly errorCode: string;
}

/** O worker desiste da reserva com o código. */
function failReservation({ runs, runId, errorCode }: FailedReservation): void {
  runs.boundaries.throwFailure({
    runId,
    activationId: runs.activationIdOf({ runId, stepName: RESERVE_STEP }),
    errorCode,
  });
}

test.describe('processos: erro na borda, no editor', () => {
  test('a captura de um erro sempre interrompe, e o painel explica por que a escolha está travada', async ({
    page,
    processes,
  }) => {
    processes.seed(
      withStepKind({ seed: processWithEvents({}), kind: 'automated-task' }),
    );
    const panel = await openBlock({ page, label: EVENT_STEP.name });
    await panel
      .getByRole('button', { name: 'Adicionar evento de borda' })
      .click();

    await panel.getByRole('button', { name: 'Adicionar erro' }).click();

    const interrupting = panel.getByLabel(/^Interrompe a atividade/);
    await expect(interrupting).toBeChecked();
    await expect(interrupting).toBeDisabled();
    await expect(interrupting).toHaveAccessibleDescription(
      'A captura de um erro sempre interrompe a atividade.',
    );
  });
});

test.describe('processos: erro na borda, na execução', () => {
  test('sem estoque, a execução segue pela borda que aponta o código, e não pela que aceita qualquer erro', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReservation({ board, processes, runs }, STOCK);
    failReservation({ runs, runId, errorCode: STOCK_CODE });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: STOCK.leadsTo });

    const timeline = await openRunTimeline(page);

    await expect(timeline).toContainText(
      `(código ${STOCK_CODE}) lançado na etapa "${RESERVE_STEP}" pela falha da atividade`,
    );
    await expect(timeline).toContainText(
      `Erro de código ${STOCK_CODE} capturado pela borda "${STOCK.name}" na etapa "${RESERVE_STEP}", interrompendo a atividade`,
    );
  });

  test('o código que ninguém aponta cai na borda que aceita qualquer erro, e a linha do tempo diz isso', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReservation({ board, processes, runs }, BROKEN);
    failReservation({ runs, runId, errorCode: OTHER_CODE });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: BROKEN.leadsTo });

    await expect(await openRunTimeline(page)).toContainText(
      `Erro de código ${OTHER_CODE} capturado pela borda "${BROKEN.name}", que aceita qualquer erro, na etapa "${RESERVE_STEP}", interrompendo a atividade`,
    );
  });

  test('a escalação capturada sem interromper diz o código e que a borda aceita qualquer uma', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startBoundariesRun(
      { board, processes, runs },
      {
        activity: REVIEW,
        boundaries: [LEGAL],
        stops: [[REVIEW.id], [CLOSE_ID]],
      },
    );
    runs.world.record({
      run: runs.world.run(runId),
      type: 'run.escalation-caught.v1',
      body: {
        runId,
        step: REVIEW.id,
        stepName: REVIEW_STEP,
        exception: LEGAL.id,
        exceptionName: LEGAL.name,
        interrupting: false,
        anyCode: true,
        escalationCode: 'JUR',
      },
    });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: REVIEW_STEP });

    await expect(await openRunTimeline(page)).toContainText(
      `Escalação de código JUR capturada pela borda "${LEGAL.name}", que aceita qualquer escalação, na etapa "${REVIEW_STEP}", sem interromper a atividade`,
    );
  });
});
