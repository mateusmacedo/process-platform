import { expect, type Locator, type Page } from '@playwright/test';

import {
  announcement,
  card,
  cardSection,
  lane,
  openBoard,
} from './support/board-screen';
import { baselineBoard } from './support/board-service/baseline';
import { seedBinding, withDoneLane } from './support/board-setup';
import {
  decisionDialog,
  openCardProcess,
  runStep,
} from './support/card-process-screen';
import {
  MAIN_PROCESS_ID,
  PURCHASE_PROCESS,
  purchaseProcess,
} from './support/process-documents';
import { fillPurchaseRequest } from './support/purchase-flow';
import { test } from './support/session-test';

const PARENT = 'Item 4';
const PARENT_ID = 'item-4';
const DONE_LANE = 'Concluído';
const PURCHASE_ID = 'process-purchase';

function cardDetails(page: Page): Locator {
  return page.getByRole('dialog', { name: 'Detalhes do card' });
}

interface DelegateParams {
  readonly page: Page;
  readonly section: Locator;
  readonly stepName: string;
}

/** Delega a etapa a um card filho, pela confirmação, e espera o painel abrir o filho. */
async function delegateStep({ page, section, stepName }: DelegateParams) {
  await runStep({ section, name: stepName })
    .getByRole('button', { name: 'Delegar a um cartão filho' })
    .click();
  const confirm = page.getByRole('dialog', {
    name: `Delegar a etapa ${stepName}`,
  });
  await confirm.getByRole('button', { name: 'Criar cartão filho' }).click();
  await expect(announcement(page)).toHaveText(
    'Cartão filho criado para executar a etapa.',
  );
  await expect(cardDetails(page).getByLabel('Título')).toHaveValue(stepName);
}

test.describe('quadro kanban: etapa delegada a um card filho', () => {
  test.beforeEach(({ board }) => {
    board.seedBoard(withDoneLane({ seed: baselineBoard(), laneId: 'done' }));
  });

  test('o filho levado à coluna de conclusão conclui a etapa do pai', async ({
    page,
    board,
    runs,
  }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'todo', processId: MAIN_PROCESS_ID },
    });
    runs.startOnCard({ cardId: PARENT_ID, bindingKey: MAIN_PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: PARENT });

    await delegateStep({ page, section, stepName: 'Primeira etapa' });

    const childStep = cardSection(cardDetails(page), 'Etapa do processo');
    await expect(childStep).toContainText(
      'Este cartão executa a etapa Primeira etapa (Etapa) do processo de outro cartão.',
    );
    await expect(childStep).toContainText('Aberta: espera a decisão.');
    await expect(card(page, 'Primeira etapa')).toContainText('Etapa delegada');
    await cardDetails(page).getByLabel('Coluna').selectOption({
      label: DONE_LANE,
    });

    await expect.poll(() => runs.lifecycleOf(PARENT_ID)).toBe('closed');
    expect(runs.openStepNames(PARENT_ID)).toEqual([]);
    await childStep
      .getByRole('button', { name: 'Abrir o cartão dono' })
      .click();
    await expect(cardDetails(page).getByLabel('Título')).toHaveValue(PARENT);
    await expect(cardSection(cardDetails(page), 'Processo')).toContainText(
      'O processo terminou: Concluído.',
    );
  });

  test('a etapa que pede dados é decidida no filho, que só então vai para a conclusão', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const stepName = 'Preencher o pedido';
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'todo', processId: PURCHASE_ID },
    });
    runs.startOnCard({ cardId: PARENT_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: PARENT });
    await delegateStep({ page, section, stepName });

    const details = cardDetails(page);
    await details.getByLabel('Coluna').selectOption({ label: DONE_LANE });
    await expect(
      page.getByText(
        'O cartão não pode ir para a coluna de conclusão enquanto tiver bloqueios, filhos pendentes ou a etapa delegada ainda pedir dados.',
      ),
    ).toBeVisible();
    await expect(
      lane(page, DONE_LANE).getByRole('heading', { name: stepName }),
    ).toHaveCount(0);

    const childStep = cardSection(details, 'Etapa do processo');
    await childStep.getByRole('button', { name: 'Decidir a etapa' }).click();
    const dialog = decisionDialog({ page, stepName });
    await fillPurchaseRequest(dialog);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect(dialog).toBeHidden();

    await expect
      .poll(() => board.cardTitles({ columnName: DONE_LANE }))
      .toEqual([stepName]);
    expect(runs.openStepNames(PARENT_ID)).toEqual(['Aprovar a compra']);
    await childStep
      .getByRole('button', { name: 'Abrir o cartão dono' })
      .click();
    const parentSection = cardSection(cardDetails(page), 'Processo');
    await expect(
      runStep({ section: parentSection, name: 'Aprovar a compra' }),
    ).toBeVisible();
    await expect(parentSection).toContainText(
      `${PURCHASE_PROCESS}, versão 1, iniciado à mão no cartão.`,
    );
  });
});
