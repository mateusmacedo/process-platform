import { expect, type Locator, type Page } from '@playwright/test';

import type { ProcessRuns } from './support/execution/process-runs';
import {
  type BoundariesFixtures,
  pathOf,
  RESERVE_STEP,
  startBoundariesRun,
} from './support/process-boundaries';
import {
  IMPORTED_DECLARATIONS,
  NO_STOCK,
  RESERVE_BY_CONTRACT,
} from './support/process-contracts';
import {
  RESERVE,
  STOCK_TITLE,
} from './support/process-service/contract-samples';
import { returnToTab } from './support/return-to-tab';
import { openRun } from './support/run-boundaries-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const OPERATION_FIELD = 'Operação do serviço';
const ANSWER_FIELD = 'reserva';
const RESERVATION = 'RES-1';

/** A execução parada na reserva guiada pelo contrato importado, com a borda do erro 409 dele. */
function startReservation(fixtures: BoundariesFixtures): string {
  return startBoundariesRun(fixtures, {
    activity: RESERVE_BY_CONTRACT,
    boundaries: [NO_STOCK],
    declarations: IMPORTED_DECLARATIONS,
    stops: [
      [{ step: RESERVE_BY_CONTRACT.id, wait: { kind: 'activity' } }],
      [pathOf(NO_STOCK)],
    ],
  });
}

interface ReservationAt {
  readonly runs: ProcessRuns;
  readonly runId: string;
}

function reservationId({ runs, runId }: ReservationAt): string {
  return runs.activationIdOf({ runId, stepName: RESERVE_STEP });
}

/** Abre, em "Intervenções", a janela que resolve a reserva parada. */
async function openResolution(page: Page): Promise<Locator> {
  await page.goto('/processos/intervencoes');
  await page
    .getByRole('button', { name: `Resolver a intervenção de ${RESERVE_STEP}` })
    .click();
  return page.getByRole('dialog', { name: `Resolver: ${RESERVE_STEP}` });
}

test.describe('processos: a operação do contrato importado na execução', () => {
  test('a etapa em curso diz a operação e como ela é chamada', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReservation({ board, processes, runs });

    await openRun(page, runId);
    const panel = await openCurrentStep({ page, step: RESERVE_STEP });

    const operation = panel.getByRole('region', { name: OPERATION_FIELD });
    await expect(operation).toContainText(
      `"${RESERVE.name}", de "${STOCK_TITLE}" (escolhida no desenho)`,
    );
    await expect(operation).toContainText(RESERVE.sourceKey);
  });

  test('o erro que o contrato declara segue pela borda dele', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReservation({ board, processes, runs });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: RESERVE_STEP });

    runs.boundaries.throwFailure({
      runId,
      activationId: reservationId({ runs, runId }),
      errorCode: String(RESERVE.failure?.errorCode),
    });
    await returnToTab(page);

    await expectCurrentStep({ page, step: NO_STOCK.leadsTo });
  });

  test('confirmar o resultado pede os campos da resposta da operação', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = startReservation({ board, processes, runs });
    const { incidentId } = runs.activities.fail({
      runId,
      activationId: reservationId({ runs, runId }),
      cause: 'uncertain-effect',
      detail: { code: null, message: 'A resposta do estoque não chegou.' },
    });

    const dialog = await openResolution(page);
    await dialog
      .getByLabel('O que fazer')
      .selectOption({ label: 'Confirmar o resultado' });
    await dialog.getByLabel(ANSWER_FIELD).fill(RESERVATION);
    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(dialog).toBeHidden();
    expect(runs.incidentById({ runId, incidentId }).state).toBe('resolved');
  });
});
