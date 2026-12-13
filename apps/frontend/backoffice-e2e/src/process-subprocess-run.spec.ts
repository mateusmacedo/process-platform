import { expect, type Page } from '@playwright/test';

import { announcement, openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import {
  AFTER_ID,
  AFTER_STEP,
  CALL_ID,
  CALL_STEP,
  CHILD_CALLER_ID,
  CHILD_CALLER_NAME,
  CHILD_STEP,
  type ChildCallerParams,
  childCallerProcess,
  OUTPUT_KEY,
} from './support/process-child';
import { EXAMPLE_PROCESS } from './support/process-documents';
import { returnToTab } from './support/return-to-tab';
import { expectCurrentStep } from './support/run-diagram-screen';
import {
  E2E_WORKSPACE,
  type SessionFixtures,
  test,
} from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const RUNS_ADDRESS = '/processos/execucao';
const CHILD_PROCESS = `${EXAMPLE_PROCESS}, versão 1`;
const CHILD_NOTE =
  'Esta é uma execução filha: pausar e retomar valem na execução mãe, e as filhas acompanham. Cancelar vale e abre uma intervenção na mãe.';
const FAILED_CAUSE = 'A execução filha falhou ou foi cancelada.';
const RECEIPT = 'R-100';
const CANCEL_ACCEPTED =
  'Cancelamento pedido. O processo encerra quando as etapas a desfazer, se houver, terminarem.';

type Fixtures = Pick<SessionFixtures, 'board' | 'processes' | 'runs'>;

interface StartedRuns {
  readonly runId: string;
  readonly childRunId: string;
}

/**
 * O "Pedido com filha" no "Item 4": a mãe abre a etapa que chama o "Processo de exemplo", e a filha corre pelo roteiro
 * dele (a "Primeira etapa"); depois da filha, a mãe abre "Fechar o pedido".
 */
function startMother(
  { board, processes, runs }: Fixtures,
  params: ChildCallerParams = {},
): StartedRuns {
  processes.seed(childCallerProcess(params));
  runs.script({
    processId: CHILD_CALLER_ID,
    stops: [[{ step: CALL_ID, wait: { kind: 'child' } }], [AFTER_ID]],
  });
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: CHILD_CALLER_ID },
  });
  const runId = runs.startOnCard({
    cardId: CARD_ID,
    bindingKey: CHILD_CALLER_ID,
  });
  return {
    runId,
    childRunId: runs.childRunIdOf({ runId, stepName: CALL_STEP }),
  };
}

function runAddress(runId: string): string {
  return `${RUNS_ADDRESS}?run=${runId}`;
}

function endsWithRun(runId: string): RegExp {
  return new RegExp(`run=${runId.replaceAll('.', '\\.')}$`);
}

interface InterventionPost {
  readonly runId: string;
  readonly path: 'pauses' | 'resumptions';
}

interface PostedIntervention {
  readonly status: number;
  readonly code: string;
}

/** O pedido que a tela da filha não faz, pela origem do painel: o falso do `run` responde e o contrato confere. */
async function postIntervention(
  page: Page,
  { runId, path }: InterventionPost,
): Promise<PostedIntervention> {
  const url = `/panel-api/v1/workspaces/${E2E_WORKSPACE.id}/runs/${runId}/${path}`;
  return page.evaluate(
    async (call) => {
      const response = await fetch(call.url, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Idempotency-Key': call.key,
        },
        body: JSON.stringify({}),
      });
      const answered = (await response.json()) as {
        readonly error?: { readonly code?: string };
      };
      return { status: response.status, code: answered.error?.code ?? '' };
    },
    { url, key: `e2e-${path}-${Date.now()}` },
  );
}

test.describe('processos: subprocesso que chama uma versão publicada', () => {
  test('a mãe espera a filha no cartão, e o link leva à execução filha, que aponta para a mãe e não oferece pausar', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId, childRunId } = startMother({ board, processes, runs });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await expect(
      situationTitle(section, 'Aguardando a execução filha'),
    ).toBeVisible();
    await expect(section).toContainText(
      `A etapa "${CALL_STEP}" espera a execução filha terminar.`,
    );
    const waiting = runStep({ section, name: CALL_STEP });
    await expect(waiting).toContainText('Espera a execução filha terminar.');
    await waiting.getByRole('link', { name: 'Abrir a execução filha' }).click();

    await expect(page).toHaveURL(endsWithRun(childRunId));
    await expect(
      page.getByRole('heading', { level: 1, name: 'Execução do processo' }),
    ).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Execução mãe' }),
    ).toHaveAttribute('href', runAddress(runId));
    await expect(
      page.getByText('Execução filha', { exact: true }),
    ).toBeVisible();
    await expectCurrentStep({ page, step: CHILD_STEP });
    await expect(page.getByText(CHILD_NOTE)).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Pausar processo' }),
    ).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Cancelar processo' }),
    ).toBeVisible();

    await page.getByRole('link', { name: 'Execução mãe' }).click();

    await expect(page).toHaveURL(endsWithRun(runId));
    await expectCurrentStep({ page, step: CALL_STEP });
  });

  test('a lista de execuções marca a filha e leva à execução mãe', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId } = startMother({ board, processes, runs });

    await page.goto(RUNS_ADDRESS);

    const table = page.getByRole('table', { name: 'Execuções de processo' });
    const child = table.getByRole('row').filter({ hasText: 'Filha da' });
    await expect(child).toHaveCount(1);
    await expect(child).toContainText(CHILD_PROCESS);
    await expect(
      table.getByRole('row').filter({ hasText: CHILD_CALLER_NAME }),
    ).not.toContainText('Filha da');
    await child
      .getByRole('link', { name: `Ver a execução mãe de ${CHILD_PROCESS}` })
      .click();

    await expect(page).toHaveURL(endsWithRun(runId));
    await expectCurrentStep({ page, step: CALL_STEP });
  });

  test('concluída a filha, a mãe segue com a etapa seguinte', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId, childRunId } = startMother({ board, processes, runs });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(runStep({ section, name: CALL_STEP })).toBeVisible();

    runs.completeChild(childRunId);
    await returnToTab(page);

    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await expect(runStep({ section, name: AFTER_STEP })).toBeVisible();
    await expect(runStep({ section, name: CALL_STEP })).toHaveCount(0);
    expect(runs.timelineTypes(runId)).toEqual(
      expect.arrayContaining([
        'run.child-started.v1',
        'run.child-closed.v1',
        'run.step-decided.v1',
      ]),
    );
  });

  test('a filha que falha vira intervenção na mãe, e repetir a etapa abre outra filha', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId, childRunId } = startMother({ board, processes, runs });
    runs.failChild(childRunId);

    await page.goto('/processos/intervencoes');

    const row = page
      .getByRole('table', { name: 'Intervenções abertas' })
      .getByRole('row')
      .filter({ hasText: CALL_STEP });
    await expect(row).toContainText(FAILED_CAUSE);
    await page
      .getByRole('button', { name: `Resolver a intervenção de ${CALL_STEP}` })
      .click();
    const dialog = page.getByRole('dialog', { name: `Resolver: ${CALL_STEP}` });
    await expect(
      dialog.getByLabel('O que fazer').getByRole('option'),
    ).toHaveText(['Repetir a etapa', 'Pular a etapa', 'Confirmar o resultado']);

    await dialog.getByRole('button', { name: 'Repetir etapa' }).click();

    await expect(page.getByText('Nenhuma intervenção aberta.')).toBeVisible();
    const retried = runs.childRunIdOf({ runId, stepName: CALL_STEP });
    expect(retried).not.toBe(childRunId);
    expect(runs.world.run(retried).lifecycle).toBe('active');
    expect(runs.world.run(childRunId).closing?.cause).toBe('failed');
    expect(runs.timelineTypes(runId)).toEqual(
      expect.arrayContaining([
        'run.child-closed.v1',
        'run.incident-opened.v1',
        'run.incident-resolved.v1',
      ]),
    );
  });

  test('a filha que falha também se resolve confirmando o resultado, com o valor da saída', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId, childRunId } = startMother({ board, processes, runs });
    runs.failChild(childRunId);
    await page.goto('/processos/intervencoes');
    await page
      .getByRole('button', { name: `Resolver a intervenção de ${CALL_STEP}` })
      .click();
    const dialog = page.getByRole('dialog', { name: `Resolver: ${CALL_STEP}` });
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Confirmar o resultado',
    });
    await dialog.getByLabel(OUTPUT_KEY).fill(RECEIPT);

    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(page.getByText('Nenhuma intervenção aberta.')).toBeVisible();
    expect(runs.openStepNames(CARD_ID)).toEqual([AFTER_STEP]);
    const requested = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.incident-resolution-requested.v1');
    expect(requested?.body).toMatchObject({
      kind: 'confirm',
      values: { [OUTPUT_KEY]: RECEIPT },
    });
  });
});

test.describe('processos: pausa e cancelamento com execução filha', () => {
  test('a pausa pedida da mãe só vale no ponto seguro, com a filha pausada, e a retomada chega à filha', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    runs.holdPauses();
    const { runId, childRunId } = startMother({ board, processes, runs });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await section.getByRole('button', { name: 'Pausar processo' }).click();

    await expect(situationTitle(section, 'Pausa solicitada')).toBeVisible();
    expect(runs.world.run(childRunId).lifecycle).toBe('active');

    runs.reachSafePoint(runId);
    await returnToTab(page);

    await expect(situationTitle(section, 'Processo pausado')).toBeVisible();
    expect(runs.world.run(childRunId).lifecycle).toBe('paused');
    expect(runs.world.tasks.map((task) => task.state)).toEqual(['blocked']);

    await section.getByRole('button', { name: 'Retomar processo' }).click();

    await expect(
      situationTitle(section, 'Aguardando a execução filha'),
    ).toBeVisible();
    expect(runs.world.run(childRunId).lifecycle).toBe('active');
    expect(runs.world.tasks.map((task) => task.state)).toEqual(['open']);
  });

  test('a filha recusa pausar e retomar por conta própria', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { childRunId } = startMother({ board, processes, runs });
    await page.goto(runAddress(childRunId));
    await expectCurrentStep({ page, step: CHILD_STEP });

    const pause = await postIntervention(page, {
      runId: childRunId,
      path: 'pauses',
    });
    const resume = await postIntervention(page, {
      runId: childRunId,
      path: 'resumptions',
    });

    expect(pause).toEqual({ status: 409, code: 'run_is_child' });
    expect(resume).toEqual({ status: 409, code: 'run_is_child' });
    expect(runs.world.run(childRunId).lifecycle).toBe('active');
  });

  test('cancelar a mãe com a política padrão cancela a filha junto, sem abrir intervenção', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId, childRunId } = startMother({ board, processes, runs });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await section.getByRole('button', { name: 'Cancelar processo' }).click();
    await page
      .getByRole('dialog', { name: `Cancelar o processo ${CHILD_CALLER_NAME}` })
      .getByRole('button', { name: 'Cancelar processo' })
      .click();

    await expect(announcement(page)).toHaveText(CANCEL_ACCEPTED);
    expect(runs.world.run(runId).closing?.cause).toBe('cancelled');
    expect(runs.world.run(childRunId).closing?.cause).toBe('cancelled');
    expect(runs.world.incidents).toEqual([]);
    expect(runs.timelineTypes(runId)).toContain('run.child-closed.v1');
    expect(runs.world.tasks.map((task) => task.state)).toEqual(['closed']);
  });

  test('cancelar a mãe com "let-finish" deixa a filha seguir até o fim', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const { runId, childRunId } = startMother(
      { board, processes, runs },
      { cancelPropagation: 'let-finish' },
    );
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await section.getByRole('button', { name: 'Cancelar processo' }).click();
    await page
      .getByRole('dialog', { name: `Cancelar o processo ${CHILD_CALLER_NAME}` })
      .getByRole('button', { name: 'Cancelar processo' })
      .click();

    await expect(announcement(page)).toHaveText(CANCEL_ACCEPTED);
    expect(runs.world.run(runId).closing?.cause).toBe('cancelled');
    expect(runs.world.run(childRunId).lifecycle).toBe('active');
    expect(runs.world.tasks.map((task) => task.state)).toEqual(['open']);

    runs.completeChild(childRunId);

    expect(runs.world.run(childRunId).closing?.cause).toBe('completed');
    expect(runs.world.run(runId).closing?.cause).toBe('cancelled');
    expect(runs.world.incidents).toEqual([]);
  });
});
