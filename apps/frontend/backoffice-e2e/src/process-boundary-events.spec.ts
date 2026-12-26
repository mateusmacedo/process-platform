import { expect } from '@playwright/test';

import { dragToArea } from './flow-drag';
import { openBoard } from './support/board-screen';
import {
  openCardProcess,
  openStepDecision,
  runStep,
} from './support/card-process-screen';
import {
  BOUNDARIES_CARD,
  type BoundarySample,
  CLOSE_ID,
  PAY_REF,
  PAYMENT,
  PAYMENT_BLOCK,
  pathOf,
  REVIEW,
  REVIEW_STEP,
  startBoundariesRun,
} from './support/process-boundaries';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { canvas, openBlock } from './support/process-editor-screen';
import {
  EVENT_STEP,
  processWithEvents,
  withStepKind,
} from './support/process-events';
import { saveDraft } from './support/process-workspace-screen';
import {
  armedBoundaries,
  openRun,
  openRunTimeline,
} from './support/run-boundaries-screen';
import {
  expectCurrentStep,
  openCurrentStep,
  runDiagram,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const DUE_AT = '2026-12-22T09:30:00Z';
const LATE: BoundarySample = {
  id: 'late',
  name: 'Passou de dois dias',
  interrupting: false,
  definition: { type: 'timer', timeDuration: 'P2D' },
  leadsTo: 'Avisar o gerente',
};
const CANCELLED: BoundarySample = {
  id: 'cancelled',
  name: 'Cliente cancelou',
  interrupting: true,
  definition: { type: 'message', messageRef: 'm-cancel' },
  leadsTo: 'Encerrar o pedido',
};
const MISSING: BoundarySample = {
  id: 'missing',
  name: 'Falta documento',
  interrupting: true,
  leadsTo: 'Pedir o documento',
};
const LEGAL: BoundarySample = {
  id: 'legal',
  name: 'Precisa do jurídico',
  interrupting: false,
  definition: { type: 'escalation', escalationRef: 'x-legal' },
  leadsTo: 'Consultar o jurídico',
};

interface PlacedNode {
  readonly type: string;
  readonly parentId?: string;
  readonly position: { readonly x: number; readonly y: number };
}

/** Os eventos de borda do rascunho gravado, com a etapa a que estão presos e a posição a partir dela. */
function boundariesOf(draftText: string): readonly PlacedNode[] {
  const { graph } = JSON.parse(draftText) as {
    readonly graph: { readonly nodes: readonly PlacedNode[] };
  };
  return graph.nodes.filter((node) => node.type === 'exception');
}

test.describe('processos: eventos de borda no editor', () => {
  test('o evento arrastado pelo contorno guarda o lugar novo e continua preso à etapa', async ({
    page,
    processes,
  }) => {
    processes.seed(
      withStepKind({ seed: processWithEvents({}), kind: 'human-task' }),
    );
    const panel = await openBlock({ page, label: EVENT_STEP.name });
    await panel
      .getByRole('button', { name: 'Adicionar evento de borda' })
      .click();
    const boundary = canvas(page).getByRole('group', {
      name: `Evento de borda, preso a ${EVENT_STEP.name}`,
      exact: true,
    });

    await dragToArea({
      page,
      from: boundary.getByTitle(/.+/).first(),
      area: canvas(page).getByRole('group', {
        name: `Tarefa humana: ${EVENT_STEP.name}`,
      }),
      offset: { x: 0, y: 20 },
    });
    await saveDraft(page);

    const [placed] = boundariesOf(processes.draftText(MAIN_PROCESS_ID));
    expect(placed?.parentId).toBe(EVENT_STEP.step);
    expect(placed?.position.x).toBeLessThan(0);
  });
});

test.describe('processos: eventos de borda na execução', () => {
  test('a tarefa só oferece os eventos que a pessoa aciona', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    startBoundariesRun(
      { board, processes, runs },
      {
        activity: REVIEW,
        boundaries: [LATE, CANCELLED, MISSING, LEGAL],
        stops: [[REVIEW.id], [pathOf(MISSING)]],
      },
    );
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: BOUNDARIES_CARD });
    const dialog = await openStepDecision({
      page,
      section,
      stepName: REVIEW_STEP,
    });
    await dialog
      .getByLabel('O que fazer')
      .selectOption({ label: 'Acionar uma exceção' });

    await expect(
      dialog.getByLabel('Exceção', { exact: true }).getByRole('option'),
    ).toHaveText([
      'Selecione',
      `${MISSING.name} (interrompe a etapa)`,
      `${LEGAL.name} (abre um caminho a mais, e a etapa continua)`,
    ]);
  });

  test('acionar o evento que interrompe leva ao caminho dele, e a linha do tempo diz quem o acionou', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startBoundariesRun(
      { board, processes, runs },
      {
        activity: REVIEW,
        boundaries: [MISSING],
        stops: [[REVIEW.id], [pathOf(MISSING)]],
      },
    );
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: BOUNDARIES_CARD });
    const dialog = await openStepDecision({
      page,
      section,
      stepName: REVIEW_STEP,
    });
    await dialog
      .getByLabel('O que fazer')
      .selectOption({ label: 'Acionar uma exceção' });
    await dialog
      .getByLabel('Exceção', { exact: true })
      .selectOption({ label: `${MISSING.name} (interrompe a etapa)` });
    await dialog.getByRole('button', { name: 'Acionar exceção' }).click();
    await expect(runStep({ section, name: MISSING.leadsTo })).toBeVisible();

    await openRun(page, runId);
    await expectCurrentStep({ page, step: MISSING.leadsTo });

    await expect(await openRunTimeline(page)).toContainText(
      `Borda "${MISSING.name}" acionada por uma pessoa na etapa "${REVIEW_STEP}", interrompendo a atividade`,
    );
  });

  test('o painel da etapa diz os eventos ativos, o que os dispara e se interrompem', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startBoundariesRun(
      { board, processes, runs },
      {
        activity: REVIEW,
        boundaries: [CANCELLED, MISSING, LEGAL],
        stops: [[REVIEW.id], [CLOSE_ID]],
      },
    );
    await openRun(page, runId);

    const panel = await openCurrentStep({ page, step: REVIEW_STEP });

    await expect(armedBoundaries(panel).getByRole('listitem')).toHaveText([
      new RegExp(
        `^${CANCELLED.name}.*por uma mensagem; interrompe a atividade\\.$`,
      ),
      new RegExp(`^${MISSING.name}.*por um erro; interrompe a atividade\\.$`),
      new RegExp(`^${LEGAL.name}.*por uma escalação; a atividade continua\\.$`),
    ]);
  });

  test('o evento preso a um subprocesso aparece no painel dele enquanto a etapa de dentro está em curso', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startBoundariesRun(
      { board, processes, runs },
      {
        activity: PAYMENT,
        boundaries: [LATE],
        stops: [
          [
            {
              step: PAY_REF,
              boundaryClocks: [
                { step: PAYMENT.id, boundary: LATE.id, dueAt: DUE_AT },
              ],
            },
          ],
          [CLOSE_ID],
        ],
      },
    );
    await openRun(page, runId);

    await runDiagram(page)
      .getByRole('group', {
        name: new RegExp(`^Subprocesso: ${PAYMENT_BLOCK}`),
      })
      .press('Enter');

    const armed = armedBoundaries(
      page.getByRole('complementary', { name: PAYMENT_BLOCK }),
    );
    await expect(armed).toContainText(LATE.name);
    await expect(armed.locator(`time[datetime="${DUE_AT}"]`)).toBeVisible();
  });
});
