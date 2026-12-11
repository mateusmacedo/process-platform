import { expect } from '@playwright/test';

import { announcement, openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  openStepDecision,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import { REFUSED_PURCHASE_RUN } from './support/execution/run-scripts';
import { purchaseProcess } from './support/process-documents';
import {
  completePurchaseRequest,
  fillPurchaseRequest,
  PURCHASE_REQUEST,
} from './support/purchase-flow';
import { test } from './support/session-test';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const PURCHASE_ID = 'process-purchase';
const DECIDED = 'Decisão gravada. O processo segue em instantes.';

test.describe('quadro kanban: etapas do processo no card', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
  });

  test('a janela de decisão pede os campos obrigatórios e conclui a etapa com eles', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await expect(section).toContainText(
      'A etapa "Preencher o pedido" espera uma pessoa decidir.',
    );

    const dialog = await openStepDecision({
      page,
      section,
      stepName: 'Preencher o pedido',
    });
    await expect(dialog).toContainText(
      'Tarefa humana, na versão 1 do processo.',
    );
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      'Preencha: Item, Valor, Origem.',
    );
    await fillPurchaseRequest(dialog);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(announcement(page)).toHaveText(DECIDED);
    await expect(runStep({ section, name: 'Aprovar a compra' })).toBeVisible();
    await expect(runStep({ section, name: 'Preencher o pedido' })).toHaveCount(
      0,
    );
    const decided = runs.world.tasks.find(
      (task) => task.stepName === 'Preencher o pedido',
    );
    expect(decided?.decision?.values).toMatchObject({
      item: PURCHASE_REQUEST.item,
      amount: Number(PURCHASE_REQUEST.amount),
      origin: PURCHASE_REQUEST.origin,
      urgent: true,
    });
  });

  test('a aprovação rejeitada encerra o processo com o desfecho "Recusado"', async ({
    page,
    runs,
  }) => {
    runs.script(REFUSED_PURCHASE_RUN);
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completePurchaseRequest({ page, section });

    const dialog = await openStepDecision({
      page,
      section,
      stepName: 'Aprovar a compra',
    });
    const path = dialog.getByLabel('Caminho');
    await expect(path.getByRole('option')).toHaveText([
      'Selecione',
      'Aprovado',
      'Rejeitado',
    ]);
    await dialog.getByRole('button', { name: 'Seguir pelo caminho' }).click();
    await expect(dialog.getByRole('alert')).toHaveText('Preencha: Parecer.');
    await dialog.getByLabel('Parecer').fill('Fora do orçamento.');
    await dialog.getByRole('button', { name: 'Seguir pelo caminho' }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      'Escolha o caminho por onde o processo segue.',
    );
    await path.selectOption({ label: 'Rejeitado' });
    await dialog.getByRole('button', { name: 'Seguir pelo caminho' }).click();

    await expect(dialog).toBeHidden();
    await expect(situationTitle(section, 'Movimento salvo')).toBeVisible();
    await expect(section).toContainText('O processo terminou: Recusado.');
    const approval = runs.world.tasks.find(
      (task) => task.stepName === 'Aprovar a compra',
    );
    expect(approval?.decision?.exits).toEqual(['rejected']);
  });

  test('a linha do tempo conta o início, a etapa resolvida e a etapa aberta, do fato mais recente ao mais antigo', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completePurchaseRequest({ page, section });
    await expect(runStep({ section, name: 'Aprovar a compra' })).toBeVisible();

    await section.getByText('Linha do tempo', { exact: true }).click();

    const entries = section.getByRole('listitem').filter({
      hasNotText: /Decidir a etapa/,
    });
    await expect(entries).toHaveText([
      /Etapa "Aprovar a compra" à espera de uma pessoa$/,
      /Etapa "Preencher o pedido" resolvida$/,
      /Etapa "Preencher o pedido" à espera de uma pessoa$/,
      /Processo iniciado à mão no cartão$/,
    ]);
    await expect(section).toContainText(
      'Última mudança: Etapa "Aprovar a compra" à espera de uma pessoa',
    );
  });
});
