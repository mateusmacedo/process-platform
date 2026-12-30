import { expect, type Page } from '@playwright/test';

import { dragToArea } from './flow-drag';
import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import { openCardProcess } from './support/card-process-screen';
import { PURCHASE_PROCESS, purchaseProcess } from './support/process-documents';
import { completePurchaseRequest } from './support/purchase-flow';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';
import { inWorkspace } from './support/workspaces';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const PURCHASE_ID = 'process-purchase';
const RUNS_ADDRESS = '/processos/execucao';

/** WHY: no desenho deste processo dois blocos se sobrepõem, e o clique cairia no vizinho; "Organizar" os separa. */
async function organizeDiagram(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Organizar' }).click();
}

function runHeading(page: Page) {
  return page.getByRole('heading', {
    level: 1,
    name: 'Execução do processo',
  });
}

test.describe('processos: diagrama da execução', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
  });

  test('"Ver diagrama da execução" abre o diagrama do card com a etapa atual e a concluída marcadas', async ({
    page,
    runs,
  }) => {
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: PURCHASE_ID,
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completePurchaseRequest({ page, section });

    await section
      .getByRole('link', { name: 'Ver diagrama da execução' })
      .click();

    await expect(page).toHaveURL(inWorkspace(`${RUNS_ADDRESS}?run=${runId}`));
    await expect(runHeading(page)).toBeVisible();
    await expect(
      page.getByRole('heading', { level: 2, name: PURCHASE_PROCESS }),
    ).toBeVisible();
    await expectCurrentStep({ page, step: 'Aprovar a compra' });
    await expect(
      runDiagram(page).getByLabel(/Preencher o pedido.*, concluída$/),
    ).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Todas as execuções' }),
    ).toHaveAttribute('href', inWorkspace(RUNS_ADDRESS));
  });

  test('no diagrama, organizar separa os blocos, o selecionado mostra os registros da etapa e arrastar só arruma a tela', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completePurchaseRequest({ page, section });
    await section
      .getByRole('link', { name: 'Ver diagrama da execução' })
      .click();
    await expectCurrentStep({ page, step: 'Aprovar a compra' });
    const restore = page.getByRole('button', { name: 'Voltar ao desenho' });
    await expect(restore).toBeDisabled();

    await organizeDiagram(page);
    await expect(restore).toBeEnabled();
    const request = runDiagram(page).getByLabel(
      /Preencher o pedido.*, concluída$/,
    );
    await request.click();

    const panel = page.getByRole('complementary', {
      name: 'Preencher o pedido',
    });
    const records = panel.getByRole('region', { name: 'Registros' });
    await expect(records).toContainText('Concluída');
    await expect(
      panel
        .getByRole('region', { name: 'Segue para' })
        .getByRole('button', { name: 'Aprovar a compra' }),
    ).toBeVisible();

    const before = await request.boundingBox();
    await dragToArea({
      page,
      from: request,
      area: runDiagram(page),
      offset: { x: 90, y: 90 },
    });
    await expect
      .poll(async () => (await request.boundingBox())?.x)
      .not.toBe(before?.x);

    await restore.click();
    await expect(restore).toBeDisabled();
  });

  test('a execução que o serviço não conhece mostra o aviso e leva à lista', async ({
    page,
  }) => {
    await page.goto(`${RUNS_ADDRESS}?run=run-que-nao-existe`);

    await expect(runHeading(page)).toBeVisible();
    await expect(
      page.getByText(
        'Esta execução não está no espaço, ou o início dela ainda não chegou.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Ver todas as execuções' }),
    ).toHaveAttribute('href', inWorkspace(RUNS_ADDRESS));
  });

  test('com a leitura falhando, o diagrama avisa e mostra a execução em "Tentar de novo"', async ({
    page,
    runs,
    mockScenario,
  }) => {
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: PURCHASE_ID,
    });
    await mockScenario.start('error');
    await page.goto(`${RUNS_ADDRESS}?run=${runId}`);
    const failure = page
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível carregar a execução.' });
    await expect(failure).toBeVisible();

    await mockScenario.stop();
    await failure.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(failure).toHaveCount(0);
    await expectCurrentStep({ page, step: 'Preencher o pedido' });
  });
});
