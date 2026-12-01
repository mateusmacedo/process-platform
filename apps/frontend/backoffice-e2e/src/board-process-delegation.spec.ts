import { expect, type Locator, type Page } from '@playwright/test';
import {
  card,
  cardSection,
  closeCard,
  lane,
  openBoard,
  openCard,
} from './support/board-screen';
import { withDoneLane } from './support/board-setup';
import {
  activeStep,
  processSection,
  startProcess,
  trailSummary,
} from './support/card-process-screen';
import { initialBoard } from './support/mock-samples';
import { test } from './support/mock-test';
import {
  EXAMPLE_PROCESS,
  PURCHASE_PROCESS,
  purchaseDefinition,
} from './support/process-documents';

const PARENT = 'Item 4';
const PARENT_LANE = 'Em andamento';
const DONE_LANE = 'Concluído';

interface DelegateParams {
  readonly page: Page;
  readonly section: Locator;
  readonly stepName: string;
}

/** Cria o card filho da etapa, abre o filho pelo link da etapa e o leva à coluna de conclusão. */
async function delegateAndFinish({ page, section, stepName }: DelegateParams) {
  const step = activeStep(section, stepName);
  await step
    .getByRole('button', { name: 'Criar card filho para esta etapa' })
    .click();
  await expect(step).toContainText(
    `Card filho desta etapa: ${stepName} (${PARENT_LANE})`,
  );

  await step.getByRole('button', { name: stepName, exact: true }).click();
  const details = page.getByRole('dialog', { name: 'Detalhes do card' });
  await expect(details.getByLabel('Título')).toHaveValue(stepName);
  await details.getByLabel('Coluna').selectOption({ label: DONE_LANE });

  await closeCard(page);
  return processSection(await openCard(page, PARENT));
}

test.describe('quadro kanban: card filho de etapa do processo', () => {
  test.beforeEach(async ({ mock }) => {
    await mock.seedBoard(
      withDoneLane({ seed: initialBoard(), laneId: 'done' }),
    );
  });

  test('o filho levado à coluna de conclusão conclui a etapa do pai', async ({
    page,
  }) => {
    await openBoard(page);
    const section = await startProcess({
      page,
      cardTitle: PARENT,
      processName: EXAMPLE_PROCESS,
    });

    const parentSection = await delegateAndFinish({
      page,
      section,
      stepName: 'Primeira etapa',
    });

    await expect(
      parentSection.getByText('Concluído', { exact: true }),
    ).toBeVisible();
    await expect(trailSummary(parentSection)).toBeVisible();
    await expect(parentSection).toContainText(
      'Etapa Primeira etapa entregue a um card filho.',
    );
    await expect(parentSection).toContainText(
      'Concluída pelo card filho Primeira etapa.',
    );
  });

  test('a etapa com campo obrigatório é resolvida no card filho, que só então vai para a conclusão', async ({
    page,
    mock,
  }) => {
    const stepName = 'Preencher o pedido';
    await mock.seedDefinition(purchaseDefinition());
    await openBoard(page);
    const section = await startProcess({
      page,
      cardTitle: PARENT,
      processName: PURCHASE_PROCESS,
    });
    const parentStep = activeStep(section, stepName);
    await parentStep
      .getByRole('button', { name: 'Criar card filho para esta etapa' })
      .click();
    await expect(parentStep).toContainText(
      'A etapa é resolvida no card filho: os campos e os botões dela estão lá.',
    );
    await expect(
      parentStep.getByRole('button', { name: 'Concluir etapa' }),
    ).toHaveCount(0);

    await parentStep
      .getByRole('button', { name: stepName, exact: true })
      .click();
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await expect(details.getByLabel('Título')).toHaveValue(stepName);
    const childStep = cardSection(details, 'Etapa do processo');
    await expect(childStep).toContainText(
      `Este card executa a etapa do processo ${PURCHASE_PROCESS} do card ${PARENT}`,
    );

    await details.getByLabel('Coluna').selectOption({ label: DONE_LANE });
    await expect(
      page.getByText(/ainda pede dados: resolva a etapa no card/),
    ).toBeVisible();
    await expect(card(page, stepName)).toBeVisible();
    await expect(
      lane(page, DONE_LANE).getByRole('heading', { name: stepName }),
    ).toHaveCount(0);

    await childStep.getByLabel('Item').fill('Cadeira');
    await childStep.getByLabel('Valor').fill('450');
    await childStep.getByLabel('Origem').selectOption({ label: 'Loja' });
    await childStep.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(childStep).toContainText(
      `Etapa ${stepName} resolvida. O processo do card dono seguiu.`,
    );
    await expect(
      lane(page, DONE_LANE).getByRole('heading', { name: stepName }),
    ).toBeVisible();
    await closeCard(page);
    const parentSection = processSection(await openCard(page, PARENT));
    await expect(activeStep(parentSection, 'Aprovar a compra')).toBeVisible();
    await expect(parentSection).toContainText('Cadeira');
  });
});
