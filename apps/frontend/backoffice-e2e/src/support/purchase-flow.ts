import { expect, type Locator } from '@playwright/test';

import {
  type OpenDecisionParams,
  openStepDecision,
} from './card-process-screen';

/** O que o teste preenche na etapa "Preencher o pedido". */
export const PURCHASE_REQUEST = {
  item: 'Notebook',
  amount: '2500',
  wanted: '2026-12-01',
  origin: 'Site',
} as const;

/** Preenche, na janela de decisão, os campos da etapa "Preencher o pedido", os obrigatórios e os opcionais. */
export async function fillPurchaseRequest(dialog: Locator) {
  await dialog.getByLabel('Item', { exact: true }).fill(PURCHASE_REQUEST.item);
  await dialog
    .getByLabel('Valor', { exact: true })
    .fill(PURCHASE_REQUEST.amount);
  await dialog
    .getByLabel('Data desejada', { exact: true })
    .fill(PURCHASE_REQUEST.wanted);
  await dialog
    .getByLabel('Origem', { exact: true })
    .selectOption(PURCHASE_REQUEST.origin);
  await dialog.getByLabel('Urgente', { exact: true }).check();
}

export type PurchaseStepParams = Omit<OpenDecisionParams, 'stepName'>;

/** Decide "Preencher o pedido" com os campos preenchidos e espera a janela fechar. */
export async function completePurchaseRequest(params: PurchaseStepParams) {
  const dialog = await openStepDecision({
    ...params,
    stepName: 'Preencher o pedido',
  });
  await fillPurchaseRequest(dialog);
  await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
  await expect(dialog).toBeHidden();
}

/** Dá o parecer e aprova a compra, e espera a janela fechar. */
export async function approvePurchase(params: PurchaseStepParams) {
  const dialog = await openStepDecision({
    ...params,
    stepName: 'Aprovar a compra',
  });
  await dialog.getByLabel('Caminho').selectOption({ label: 'Aprovado' });
  await dialog.getByLabel('Parecer').fill('Cabe no orçamento.');
  await dialog.getByRole('button', { name: 'Seguir pelo caminho' }).click();
  await expect(dialog).toBeHidden();
}
