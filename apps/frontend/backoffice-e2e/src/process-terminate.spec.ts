import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { completeStep, openCardProcess } from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import { HTTP_ACTIVITY_TITLE } from './support/process-activity';
import {
  CHARGE_STEP,
  CHECK_STEP,
  CREDIT_ID,
  CREDIT_STEP,
  FLOW_EVENTS_CARD,
  FLOW_EVENTS_CARD_ID,
  FLOW_EVENTS_PROCESS_ID,
  REFUSED_END,
  seedFlowEvents,
  startOpenPaths,
} from './support/process-flow-events';
import { returnToTab } from './support/return-to-tab';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

/** O crédito é negado com a conferência e a cobrança ainda abertas, e o caminho chega ao Fim com término. */
function refuseCredit(runs: ProcessRuns, runId: string): void {
  runs.completeElsewhere({
    taskId: runs.taskIdOf({
      cardId: FLOW_EVENTS_CARD_ID,
      stepName: CREDIT_STEP,
    }),
    values: {},
  });
  runs.terminate({ runId, end: REFUSED_END, outcome: 'rejected' });
}

test.describe('processos: Fim com término na execução', () => {
  test.beforeEach(({ board, processes }) => {
    seedFlowEvents({ board, processes });
  });

  test('o término encerra o que estava aberto, e a linha do tempo conta o que saiu', async ({
    page,
    runs,
  }) => {
    const runId = startOpenPaths(runs);
    await openRun(page, runId);
    await expectCurrentStep({ page, step: CHECK_STEP });
    await expectCurrentStep({ page, step: CHARGE_STEP });

    refuseCredit(runs, runId);
    await returnToTab(page);

    const timeline = await openRunTimeline(page);
    await expect(timeline).toContainText('Encerrada por término: Recusado');
    await expect(timeline).toContainText(
      `${REFUSED_END.name}: término, encerrou tudo no processo. 2 etapas abertas foram encerradas. 1 atividade automática em curso foi cancelada, e o efeito dela pode ter ocorrido.`,
    );
    await expect(timeline).toContainText(
      `Atividade "${HTTP_ACTIVITY_TITLE}" da etapa "${CHARGE_STEP}" cancelada pelo Fim com término "${REFUSED_END.name}": o efeito dela pode ter ocorrido`,
    );
    await expect(timeline).toContainText(
      'Etapa encerrada: um Fim com término encerrou o que ainda estava aberto',
    );
    await expect(timeline).toContainText(
      `Processo encerrado pelo Fim com término "${REFUSED_END.name}": Recusado`,
    );
  });

  test('a etapa que o término tirou diz no diagrama por que acabou', async ({
    page,
    runs,
  }) => {
    const runId = startOpenPaths(runs);
    refuseCredit(runs, runId);
    await openRun(page, runId);

    await runDiagram(page)
      .getByRole('group', { name: new RegExp(`^Etapa: ${CHECK_STEP}`) })
      .click();

    await expect(
      page.getByRole('complementary', { name: CHECK_STEP }),
    ).toContainText('Encerrada por um Fim com término');
  });

  test('a tarefa que o término tirou sai da caixa de tarefas', async ({
    page,
    runs,
  }) => {
    const runId = startOpenPaths(runs);
    await page.goto('/processos/tarefas');
    await expect(
      page.getByRole('table', { name: 'Minhas tarefas' }),
    ).toContainText(CHECK_STEP);

    refuseCredit(runs, runId);
    await page.goto('/processos/tarefas');

    await expect(
      page.getByText('Nenhuma tarefa para você neste espaço.'),
    ).toBeVisible();
  });

  test('a pessoa que conclui a etapa antes do término vê no cartão como o processo acabou', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: FLOW_EVENTS_PROCESS_ID,
      stops: [[CREDIT_ID]],
      outcome: 'rejected',
      termination: REFUSED_END,
    });
    runs.startOnCard({
      cardId: FLOW_EVENTS_CARD_ID,
      bindingKey: FLOW_EVENTS_PROCESS_ID,
    });
    await openBoard(page);
    const section = await openCardProcess({
      page,
      cardTitle: FLOW_EVENTS_CARD,
    });

    await completeStep({ page, section, stepName: CREDIT_STEP });

    await expect(section).toContainText(
      'Um Fim com término encerrou o processo: Recusado.',
    );
  });
});
