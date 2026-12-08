import { expect, type Page } from '@playwright/test';
import { dragToArea } from './flow-drag';
import { openBoard } from './support/board-screen';
import { activeStep, startProcess } from './support/card-process-screen';
import { test } from './support/mock-test';
import {
  PURCHASE_PROCESS,
  purchaseDefinition,
} from './support/process-documents';
import {
  completePurchaseRequest,
  fillPurchaseRequest,
  PURCHASE_REQUEST,
} from './support/purchase-flow';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';

const CARD = 'Item 4';

/** WHY: no desenho deste processo dois blocos se sobrepõem, e o clique cairia no vizinho; "Organizar" os separa. */
async function organizeDiagram(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Organizar' }).click();
}

test.describe('processos: diagrama aberto pelo card', () => {
  test.beforeEach(async ({ mock }) => {
    await mock.seedDefinition(purchaseDefinition());
  });

  test('"Ver diagrama" espera a gravação, mostra a etapa atual e volta ao card', async ({
    page,
    mockScenario,
  }) => {
    await openBoard(page);
    const section = await startProcess({
      page,
      cardTitle: CARD,
      processName: PURCHASE_PROCESS,
    });
    const request = activeStep(section, 'Preencher o pedido');
    await fillPurchaseRequest(request);
    await mockScenario.start('slow');
    await request.getByRole('button', { name: 'Concluir etapa' }).click();

    const link = section.getByRole('link', { name: 'Ver diagrama' });
    await link.click();
    await expect(
      section.getByRole('status').filter({
        hasText: 'Gravando o quadro antes de abrir…',
      }),
    ).toBeVisible();
    await expect(link).toHaveAttribute('aria-disabled', 'true');

    await expect(page).toHaveURL(
      /\/processos\/execucao\?ref=board-1(:|%3A)item-4$/,
    );
    await mockScenario.stop();
    await expect(
      page.getByRole('heading', { level: 1, name: 'Execução do processo' }),
    ).toBeVisible();
    await expectCurrentStep({ page, step: 'Aprovar a compra' });

    await page.getByRole('link', { name: 'Voltar ao card' }).click();
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await expect(details.getByLabel('Título')).toHaveValue(CARD);
    await expect(
      activeStep(
        details.getByRole('region', { name: 'Processo' }),
        'Aprovar a compra',
      ),
    ).toBeVisible();
  });

  test('com a gravação falhando, "Ver diagrama" fica no quadro e explica o motivo', async ({
    page,
    mockScenario,
  }) => {
    await openBoard(page);
    const section = await startProcess({
      page,
      cardTitle: CARD,
      processName: PURCHASE_PROCESS,
    });
    await mockScenario.start('unavailable');
    const request = activeStep(section, 'Preencher o pedido');
    await fillPurchaseRequest(request);
    await request.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect(
      page.getByRole('alert').filter({
        hasText: 'As últimas mudanças ainda não foram gravadas no servidor',
      }),
    ).toBeVisible();

    await section.getByRole('link', { name: 'Ver diagrama' }).click();

    await expect(
      section.getByRole('alert').filter({
        hasText:
          'O diagrama não abriu porque o quadro ainda não foi gravado no servidor. O aviso acima do quadro diz o motivo.',
      }),
    ).toBeVisible();
    await expect(page).toHaveURL(/\/quadro/);
  });
});

test.describe('processos: organização do diagrama da execução', () => {
  test.beforeEach(async ({ mock }) => {
    await mock.seedDefinition(purchaseDefinition());
  });

  test('no diagrama, organizar separa os blocos, o selecionado mostra os dados da etapa e arrastar só arruma a tela', async ({
    page,
  }) => {
    await openBoard(page);
    const section = await startProcess({
      page,
      cardTitle: CARD,
      processName: PURCHASE_PROCESS,
    });
    await completePurchaseRequest(section);
    await section.getByRole('link', { name: 'Ver diagrama' }).click();
    await expectCurrentStep({ page, step: 'Aprovar a compra' });
    const restore = page.getByRole('button', { name: 'Voltar ao desenho' });
    await expect(restore).toBeDisabled();

    await organizeDiagram(page);
    await expect(restore).toBeEnabled();
    const request = runDiagram(page).getByLabel(
      /Preencher o pedido, concluída$/,
    );
    await request.click();

    const panel = page.getByRole('complementary', {
      name: 'Preencher o pedido',
    });
    await expect(
      panel.getByText(PURCHASE_REQUEST.item, { exact: true }),
    ).toBeVisible();
    await expect(panel.getByText(PURCHASE_REQUEST.wantedText)).toBeVisible();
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
});
