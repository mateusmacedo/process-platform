import { expect, type Locator } from '@playwright/test';

import { openBoard } from './support/board-screen';
import {
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import { ERP_CONNECTION } from './support/connection-seeds';
import {
  ACTIVITY_CARD,
  CHECK_STEP,
  effectKeyOf,
  HTTP_ACTIVITY_TITLE,
  ORDER_BODY,
  REGISTER_ID,
  REGISTER_STEP,
  seedActivityRun,
  startActivityRun,
  startedEffectKeys,
} from './support/process-activity';
import { returnToTab } from './support/return-to-tab';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const RUNNING = `Executando: ${HTTP_ACTIVITY_TITLE}`;
const STARTED = `Atividade iniciada: ${HTTP_ACTIVITY_TITLE} (${ERP_CONNECTION.name})`;

interface TimelineEntryParams {
  readonly section: Locator;
  readonly text: string;
}

/** O fato da linha do tempo do cartão com o texto dado; a linha do tempo precisa estar aberta. */
function timelineEntry({ section, text }: TimelineEntryParams): Locator {
  return section.getByRole('listitem').filter({ hasText: text });
}

test.beforeEach(({ board, processes, runs }) => {
  seedActivityRun({ board, processes, runs });
});

test.describe('processos: atividade automática da execução', () => {
  test('o cartão mostra "Executando: <título>", e a execução segue com o resultado quando a atividade conclui', async ({
    page,
    runs,
  }) => {
    const { runId, activationId } = startActivityRun({ runs });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: ACTIVITY_CARD });

    await expect(
      situationTitle(section, 'Executando uma atividade'),
    ).toBeVisible();
    const register = runStep({ section, name: REGISTER_STEP });
    await expect(register).toContainText(RUNNING);
    await expect(
      register.getByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveCount(0);
    expect(runs.world.tasks).toHaveLength(0);
    expect(startedEffectKeys({ runs, runId })).toEqual([
      effectKeyOf({ runs, runId, activationId, attempt: 1 }),
    ]);

    runs.activities.complete({
      runId,
      activationId,
      output: { status: 201, body: ORDER_BODY },
      summary: 'HTTP 201',
    });
    await returnToTab(page);

    await expect(
      runStep({ section, name: CHECK_STEP }).getByRole('button', {
        name: 'Decidir a etapa',
      }),
    ).toBeVisible();
    await expect(runStep({ section, name: REGISTER_STEP })).toHaveCount(0);
    await section.getByText('Linha do tempo', { exact: true }).click();
    await expect(
      timelineEntry({ section, text: 'Atividade concluída: HTTP 201' }),
    ).toHaveCount(1);
    await expect(timelineEntry({ section, text: STARTED })).toHaveCount(1);
    expect(runs.world.run(runId).data[REGISTER_ID]?.values).toEqual({
      status: 201,
      body: ORDER_BODY,
    });
  });

  test('na execução, o painel do bloco mostra a atividade em curso', async ({
    page,
    runs,
  }) => {
    const { runId } = startActivityRun({ runs });

    await page.goto(`/processos/execucao?run=${runId}`);

    await expectCurrentStep({ page, step: REGISTER_STEP });
    await runDiagram(page)
      .getByLabel(new RegExp(`${REGISTER_STEP}.*, etapa atual$`))
      .click();
    const panel = page.getByRole('complementary', { name: REGISTER_STEP });
    await expect(
      panel.getByRole('region', { name: 'Atividade' }),
    ).toContainText(RUNNING);
  });

  test('a atividade retirada porque a etapa saiu por outro caminho fica na linha do tempo do cartão', async ({
    page,
    runs,
  }) => {
    const { runId, activationId } = startActivityRun({ runs });
    runs.activities.withdraw({ runId, activationId, reason: 'path_ended' });

    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: ACTIVITY_CARD });

    await expect(runStep({ section, name: CHECK_STEP })).toBeVisible();
    await section.getByText('Linha do tempo', { exact: true }).click();
    await expect(
      timelineEntry({
        section,
        text: 'Atividade retirada: a etapa saiu por outro caminho',
      }),
    ).toHaveCount(1);
  });
});
