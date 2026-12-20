import { expect, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { OTHER_PERSON } from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import { completeStep, openCardProcess } from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import { initialProcess, MAIN_PROCESS_ID } from './support/process-documents';
import type { ProcessSeed } from './support/process-service/world';
import { markPauseRequested } from './support/run-service/migration-service';
import {
  BOARD_PERMISSIONS,
  EXECUTION_PERMISSIONS,
  memberSession,
  PROCESS_PERMISSIONS,
  TASK_PERMISSIONS,
  test,
} from './support/session-test';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const BLOCKED_CARD_ID = 'item-3';
const FIRST_STEP = 'Primeira etapa';
const BLOCKED_REASON = 'Há um pedido pendente na execução.';
const MIGRATION_PAGE = '/processos/migracoes';
const RUN_PAGE = '/processos/execucao';
const WITHOUT_MIGRATION: readonly string[] = [
  ...BOARD_PERMISSIONS,
  ...PROCESS_PERMISSIONS,
  ...TASK_PERMISSIONS,
  ...EXECUTION_PERMISSIONS,
];

/** O processo da base com a versão 1 publicada duas vezes: a migração vai da 1 para a 2 sem mudar o desenho. */
function twoVersionsProcess(): ProcessSeed {
  const base = initialProcess();
  const first = base.versions?.[0];
  if (first === undefined) {
    throw new Error('O processo da base do e2e tem a versão 1 publicada.');
  }
  return { ...base, versions: [first, first] };
}

interface StartedRuns {
  readonly migrated: string;
  readonly blocked: string;
}

/**
 * Duas execuções da versão 1: uma migrável (a tarefa "Primeira etapa" aberta) e uma com pedido de pausa pendente, que o
 * relatório mostra como "Não migra".
 */
function startRuns(runs: ProcessRuns): StartedRuns {
  const migrated = runs.startOnCard({
    cardId: CARD_ID,
    bindingKey: MAIN_PROCESS_ID,
  });
  const blocked = runs.startOnCard({
    cardId: BLOCKED_CARD_ID,
    bindingKey: MAIN_PROCESS_ID,
  });
  markPauseRequested({ world: runs.world, runId: blocked });
  return { migrated, blocked };
}

/** Escolhe o processo e as versões, confere o mapa de nós e segue até o relatório da análise. */
async function reachReport(page: Page): Promise<void> {
  await page.goto(MIGRATION_PAGE);
  await expect(
    page.getByRole('heading', { name: 'Migração de execuções' }),
  ).toBeVisible();
  await page
    .getByLabel('Processo', { exact: true })
    .selectOption(MAIN_PROCESS_ID);
  await page.getByLabel('Versão de origem').selectOption('1');
  await page.getByLabel('Versão de destino').selectOption('2');
  await page.getByRole('button', { name: 'Continuar' }).click();
  await page.getByRole('button', { name: 'Continuar' }).click();

  const firstStepTarget = page.getByLabel(`Nó de destino para ${FIRST_STEP}`);
  await expect(firstStepTarget).toBeVisible();
  await firstStepTarget.selectOption({ label: FIRST_STEP });

  await page
    .getByRole('button', { name: 'Analisar execuções em curso' })
    .click();
}

/** Migra a execução migrável pelo relatório e espera o lote chegar a "Migrada". */
async function migrateOneRun(
  page: Page,
  runs: ProcessRuns,
  started: StartedRuns,
): Promise<string> {
  await reachReport(page);
  await page
    .getByRole('checkbox', {
      name: `Selecionar a execução ${started.migrated}`,
    })
    .check();
  await page.getByRole('button', { name: 'Continuar com 1 execução' }).click();

  const dialog = page.getByRole('dialog', { name: 'Confirmar a migração' });
  await dialog.getByLabel('Entendo que a migração não volta atrás').check();
  await dialog.getByRole('button', { name: 'Migrar 1 execução' }).click();

  const row = page.getByRole('row').filter({ hasText: started.migrated });
  await expect(row).toContainText('Migrada', { timeout: 15_000 });

  const newRunId = runs.world.run(started.migrated).closing?.migratedTo;
  if (!newRunId) {
    throw new Error('A execução antiga não aponta para a execução nova.');
  }
  return newRunId;
}

test.describe('migração de execuções entre versões', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(twoVersionsProcess());
    seedBinding({
      board,
      binding: {
        triggerColumnId: 'done',
        processId: MAIN_PROCESS_ID,
        processVersion: 1,
      },
    });
  });

  test('quem não tem executions:migrate não vê o item de menu e a URL direta leva ao acesso negado', async ({
    page,
    signIn,
  }) => {
    await signIn(
      memberSession({
        person: OTHER_PERSON,
        permissions: WITHOUT_MIGRATION,
      }),
    );
    await page.goto('/processos/intervencoes');
    await expect(
      page.getByRole('link', { name: 'Migração de execuções' }),
    ).toHaveCount(0);

    await page.goto(MIGRATION_PAGE);
    await expect(page).toHaveURL(/\/sem-acesso/);
  });

  test('o relatório separa a execução não migrável com o motivo, e o lote leva a migrável até "Migrada"', async ({
    page,
    runs,
  }) => {
    const started = startRuns(runs);

    await reachReport(page);
    const blockedRow = page
      .getByRole('row')
      .filter({ hasText: started.blocked });
    await expect(blockedRow).toContainText('Não migra');
    await expect(blockedRow).toContainText(BLOCKED_REASON);
    await expect(
      page.getByRole('checkbox', {
        name: `Selecionar a execução ${started.blocked}`,
      }),
    ).toHaveCount(0);
    await expect(
      page.getByRole('row').filter({ hasText: started.migrated }),
    ).toContainText('Migrável');

    const newRunId = await migrateOneRun(page, runs, started);
    expect(newRunId).toBe(`${started.migrated}-v2`);
    expect(runs.world.run(started.blocked).closing).toBeNull();
  });

  test('a execução migrada mostra o destino e a execução nova recebe a decisão da tarefa aberta', async ({
    page,
    runs,
  }) => {
    const started = startRuns(runs);
    const newRunId = await migrateOneRun(page, runs, started);

    await page.goto(`${RUN_PAGE}?run=${encodeURIComponent(started.migrated)}`);
    await expect(
      page.getByRole('link', { name: /Migrada para/ }),
    ).toHaveAttribute('href', new RegExp(encodeURIComponent(newRunId)));

    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completeStep({ page, section, stepName: FIRST_STEP });
    await expect
      .poll(() => runs.world.run(newRunId).closing?.cause)
      .toBe('completed');
  });
});
