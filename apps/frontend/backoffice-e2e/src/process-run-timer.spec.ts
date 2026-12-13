import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  completeStep,
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import {
  PREPARE_ID,
  PREPARE_STEP,
  SHIP_ID,
  SHIP_STEP,
  TIMER_ID,
  TIMER_STEP,
  WAITS_PROCESS_ID,
  waitsProcess,
} from './support/process-waits';
import { returnToTab } from './support/return-to-tab';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const DUE_AT = '2026-12-20T12:00:00Z';
const TIMER_WAIT = { kind: 'time', dueAt: DUE_AT } as const;

test.describe('processos: temporizador da execução', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(waitsProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: WAITS_PROCESS_ID },
    });
  });

  test('o cartão mostra o temporizador com o vencimento, e a etapa segue quando ele vence', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: WAITS_PROCESS_ID,
      stops: [[PREPARE_ID], [{ step: TIMER_ID, wait: TIMER_WAIT }], [SHIP_ID]],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: WAITS_PROCESS_ID,
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await completeStep({ page, section, stepName: PREPARE_STEP });

    await expect(
      situationTitle(section, 'Aguardando o temporizador'),
    ).toBeVisible();
    await expect(section).toContainText(
      `A etapa "${TIMER_STEP}" espera o temporizador.`,
    );
    await expect(section.getByText('Vence em:')).toBeVisible();
    await expect(
      section.locator(`time[datetime="${DUE_AT}"]`).first(),
    ).toBeVisible();
    const timer = runStep({ section, name: TIMER_STEP });
    await expect(timer).toContainText('Temporizador · Vence em');
    await expect(
      timer.getByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveCount(0);
    expect(runs.world.tasks.map((task) => task.stepName)).toEqual([
      PREPARE_STEP,
    ]);
    expect(runs.timelineTypes(runId)).toContain('run.timer-started.v1');

    runs.elapse({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: TIMER_STEP }),
    });
    await returnToTab(page);

    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await expect(
      runStep({ section, name: SHIP_STEP }).getByRole('button', {
        name: 'Decidir a etapa',
      }),
    ).toBeVisible();
    await expect(runStep({ section, name: TIMER_STEP })).toHaveCount(0);
    expect(runs.world.tasks.map((task) => task.stepName)).toEqual([
      PREPARE_STEP,
      SHIP_STEP,
    ]);
  });

  test('na execução, o painel do bloco mostra o vencimento do temporizador', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: WAITS_PROCESS_ID,
      stops: [[{ step: TIMER_ID, wait: TIMER_WAIT }], [SHIP_ID]],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: WAITS_PROCESS_ID,
    });

    await page.goto(`/processos/execucao?run=${runId}`);

    await expectCurrentStep({ page, step: TIMER_STEP });
    await runDiagram(page)
      .getByLabel(new RegExp(`${TIMER_STEP}.*, etapa atual$`))
      .click();
    const panel = page.getByRole('complementary', { name: TIMER_STEP });
    const timers = panel.getByRole('region', { name: 'Temporizador' });
    await expect(timers).toContainText('Vence em');
    await expect(timers.locator(`time[datetime="${DUE_AT}"]`)).toBeVisible();

    runs.elapse({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: TIMER_STEP }),
    });
    await returnToTab(page);

    await expectCurrentStep({ page, step: SHIP_STEP });
  });
});
