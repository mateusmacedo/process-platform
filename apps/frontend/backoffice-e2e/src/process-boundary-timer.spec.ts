import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import {
  openCardProcess,
  openStepDecision,
} from './support/card-process-screen';
import type { BoundaryClockRecord } from './support/execution/records';
import type { ScriptStep } from './support/execution/run-scripts';
import { HTTP_ACTIVITY_TITLE } from './support/process-activity';
import {
  type ActivityBlock,
  BOUNDARIES_CARD,
  type BoundariesFixtures,
  type BoundarySample,
  CHECK_ITEMS,
  CHECK_ITEMS_STEP,
  CLOSE_ID,
  pathOf,
  RESERVE,
  RESERVE_STEP,
  REVIEW,
  REVIEW_STEP,
  startBoundariesRun,
} from './support/process-boundaries';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  openBlock,
  openEditor,
  toolbar,
} from './support/process-editor-screen';
import {
  EVENT_STEP,
  openStepSimulation,
  processWithEvents,
  TOKEN,
  withStepKind,
} from './support/process-events';
import { publish, saveDraft } from './support/process-workspace-screen';
import { returnToTab } from './support/return-to-tab';
import {
  armedBoundaries,
  openRun,
  openRunTimeline,
} from './support/run-boundaries-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const DUE_AT = '2026-12-22T09:30:00Z';
const NEXT_DUE_AT = '2026-12-23T09:30:00Z';
const SUPERSEDED =
  'O processo seguiu sem esta tarefa: ela foi superada e não aceita mais ação.';
/** O aviso ao gerente: abre um caminho a mais, e a atividade continua. */
const LATE: BoundarySample = {
  id: 'late',
  name: 'Passou de dois dias',
  interrupting: false,
  definition: { type: 'timer', timeDuration: 'P2D' },
  leadsTo: 'Avisar o gerente',
};
/** O mesmo aviso, repetido três vezes. */
const REMINDER: BoundarySample = {
  ...LATE,
  id: 'reminder',
  name: 'Lembrar todo dia',
  definition: { type: 'timer', timeCycle: 'R3/P1D' },
};
/** O prazo que tira a atividade. */
const EXPIRED: BoundarySample = {
  id: 'expired',
  name: 'Prazo estourou',
  interrupting: true,
  definition: { type: 'timer', timeDuration: 'P5D' },
  leadsTo: 'Recusar por atraso',
};

interface TimedRun {
  readonly activity: ActivityBlock;
  readonly boundary: BoundarySample;
  /** O que a atividade abre; sem ele, uma tarefa de pessoa. */
  readonly opening?: Pick<ScriptStep, 'items' | 'wait'>;
  /** A ocorrência que o relógio espera e o total, na borda que se repete. */
  readonly cycle?: Pick<BoundaryClockRecord, 'occurrence' | 'occurrences'>;
}

/** Começa a execução parada na atividade, com o relógio da borda já correndo. */
function startTimedRun(
  fixtures: BoundariesFixtures,
  { activity, boundary, opening, cycle }: TimedRun,
): string {
  const step = activity.id;
  const clock = { step, boundary: boundary.id, dueAt: DUE_AT, ...cycle };
  const next = boundary.interrupting ? pathOf(boundary) : CLOSE_ID;
  return startBoundariesRun(fixtures, {
    activity,
    boundaries: [boundary],
    stops: [[{ ...opening, step, boundaryClocks: [clock] }], [next]],
  });
}

/** Prende um evento de borda de tempo à etapa da base e devolve o painel dele. */
async function addTimerBoundary(page: Page): Promise<Locator> {
  const panel = await openBlock({ page, label: EVENT_STEP.name });
  await panel
    .getByRole('button', { name: 'Adicionar evento de borda' })
    .click();
  await panel.getByRole('button', { name: 'Adicionar tempo' }).click();
  await panel.getByLabel(/^Interrompe a atividade/).uncheck();
  return panel;
}

test.describe('processos: tempo na borda, no editor', () => {
  test.beforeEach(({ processes }) => {
    processes.seed(
      withStepKind({ seed: processWithEvents({}), kind: 'human-task' }),
    );
  });

  test('a pessoa monta o aviso de dois dias sem interromper, e a versão publica', async ({
    page,
    processes,
  }) => {
    const panel = await addTimerBoundary(page);
    await panel
      .getByLabel('Unidade de duração')
      .selectOption({ label: 'dias' });
    await panel.getByLabel('Duração', { exact: true }).fill('2');
    await saveDraft(page);

    const draft = processes.draftText(MAIN_PROCESS_ID);
    expect(draft).toContain('"timeDuration":"P2D"');
    expect(draft).toContain('"interrupting":false');
    await publish(page, 1);
  });

  test('a pessoa monta o lembrete diário que para depois de cinco vezes', async ({
    page,
    processes,
  }) => {
    const panel = await addTimerBoundary(page);
    await panel
      .getByLabel('Quando dispara')
      .selectOption({ label: 'A cada intervalo' });
    await panel
      .getByLabel('Unidade de intervalo')
      .selectOption({ label: 'dias' });
    await panel.getByLabel('Intervalo', { exact: true }).fill('1');
    await panel.getByLabel('Parar depois de um número de vezes').check();
    await panel.getByLabel('Número de vezes', { exact: true }).fill('5');
    await saveDraft(page);

    expect(processes.draftText(MAIN_PROCESS_ID)).toContain(
      '"timeCycle":"R5/P1D"',
    );
  });
});

test.describe('processos: tempo na borda, na simulação', () => {
  test('quem simula faz o tempo da borda vencer, e a trilha diz que a atividade continua', async ({
    page,
    processes,
  }) => {
    const clock = {
      timeDate: null,
      timeDuration: 'P2D',
      timeCycle: null,
      occurrence: null,
    };
    const answer = openStepSimulation({
      kind: 'automated-task',
      boundaryTimers: [
        { id: LATE.id, name: LATE.name, interrupting: false, ...clock },
      ],
      answered: [
        {
          ...EVENT_STEP,
          type: 'boundary-triggered',
          token: TOKEN,
          exception: LATE.id,
          exceptionName: LATE.name,
          trigger: 'timer',
          interrupting: false,
          cancelledActivities: [],
          cancelledItems: 0,
          occurrence: null,
        },
      ],
    });
    let answers: unknown;
    processes.seed(processWithEvents({}));
    processes.answerSimulation((request) => {
      answers = request.answers;
      return answer(request);
    });
    await openEditor(page);
    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await expect(
      simulation.getByRole('list', { name: 'Tempos dos eventos de borda' }),
    ).toContainText(`${LATE.name}: vence após 2 dias; a atividade continua.`);

    await simulation
      .getByRole('button', { name: `Vencer o tempo: ${LATE.name}` })
      .click();

    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(
      `${EVENT_STEP.name}: evento de borda ${LATE.name} disparado pelo tempo; a atividade continua.`,
    );
    expect(answers).toEqual([
      {
        type: 'deadline',
        step: EVENT_STEP.step,
        token: TOKEN,
        exception: LATE.id,
      },
    ]);
  });
});

test.describe('processos: tempo na borda, na execução', () => {
  test('o tempo que não interrompe abre o aviso ao lado, e a atividade continua', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startTimedRun(
      { board, processes, runs },
      { activity: REVIEW, boundary: LATE },
    );
    await openRun(page, runId);
    const armed = armedBoundaries(
      await openCurrentStep({ page, step: REVIEW_STEP }),
    );
    await expect(armed).toContainText(
      'Dispara pelo tempo; a atividade continua.',
    );
    await expect(armed.locator(`time[datetime="${DUE_AT}"]`)).toBeVisible();

    runs.boundaries.fire({
      runId,
      step: REVIEW.id,
      boundary: LATE.id,
      opens: [pathOf(LATE)],
    });
    await returnToTab(page);

    await expectCurrentStep({ page, step: LATE.leadsTo });
    await expectCurrentStep({ page, step: REVIEW_STEP });
    await expect(await openRunTimeline(page)).toContainText(
      `Borda "${LATE.name}" disparada pelo tempo na etapa "${REVIEW_STEP}", sem interromper a atividade (previsto para `,
    );
  });

  test('o tempo que se repete mostra a ocorrência seguinte e quantas faltam', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startTimedRun(
      { board, processes, runs },
      {
        activity: REVIEW,
        boundary: REMINDER,
        cycle: { occurrence: 1, occurrences: 3 },
      },
    );
    runs.boundaries.fire({
      runId,
      step: REVIEW.id,
      boundary: REMINDER.id,
      opens: [pathOf(REMINDER)],
      nextDueAt: NEXT_DUE_AT,
    });
    await openRun(page, runId);

    const armed = armedBoundaries(
      await openCurrentStep({ page, step: REVIEW_STEP }),
    );

    await expect(armed).toContainText(
      '(ocorrência 2 de 3, falta 1 depois desta)',
    );
    await expect(
      armed.locator(`time[datetime="${NEXT_DUE_AT}"]`),
    ).toBeVisible();
  });

  test('o tempo que interrompe tira a tarefa da pessoa, que recebe a explicação ao decidir', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startTimedRun(
      { board, processes, runs },
      { activity: REVIEW, boundary: EXPIRED },
    );
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: BOUNDARIES_CARD });
    const dialog = await openStepDecision({
      page,
      section,
      stepName: REVIEW_STEP,
    });

    runs.boundaries.fire({ runId, step: REVIEW.id, boundary: EXPIRED.id });
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(SUPERSEDED);
  });

  test('a linha do tempo diz a etapa interrompida pelo tempo da borda, e a execução segue pelo caminho dela', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startTimedRun(
      { board, processes, runs },
      { activity: REVIEW, boundary: EXPIRED },
    );
    runs.boundaries.fire({ runId, step: REVIEW.id, boundary: EXPIRED.id });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: EXPIRED.leadsTo });

    const timeline = await openRunTimeline(page);

    await expect(timeline).toContainText(
      `Borda "${EXPIRED.name}" disparada pelo tempo na etapa "${REVIEW_STEP}", interrompendo a atividade (previsto para `,
    );
    await expect(timeline).toContainText(
      'Etapa interrompida por um evento de borda ou pelo prazo',
    );
  });

  test('o tempo que interrompe o "para cada" diz quantos itens ficaram sem terminar', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startTimedRun(
      { board, processes, runs },
      {
        activity: CHECK_ITEMS,
        boundary: EXPIRED,
        opening: { items: ['Caixa A', 'Caixa B', 'Caixa C'] },
      },
    );
    runs.boundaries.fire({ runId, step: CHECK_ITEMS.id, boundary: EXPIRED.id });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: EXPIRED.leadsTo });

    const timeline = await openRunTimeline(page);

    await expect(timeline).toContainText(
      `Borda "${EXPIRED.name}" disparada pelo tempo na etapa "${CHECK_ITEMS_STEP}"`,
    );
    await expect(timeline).toContainText(
      '3 itens do "para cada" foram cancelados.',
    );
  });

  test('o tempo que interrompe a atividade automática avisa que o efeito dela pode ter ocorrido', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startTimedRun(
      { board, processes, runs },
      {
        activity: RESERVE,
        boundary: EXPIRED,
        opening: { wait: { kind: 'activity' } },
      },
    );
    runs.boundaries.fire({ runId, step: RESERVE.id, boundary: EXPIRED.id });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: EXPIRED.leadsTo });

    await expect(await openRunTimeline(page)).toContainText(
      `Atividade "${HTTP_ACTIVITY_TITLE}" da etapa "${RESERVE_STEP}" cancelada pelo tempo, na borda "${EXPIRED.name}": o efeito dela pode ter ocorrido`,
    );
  });
});
