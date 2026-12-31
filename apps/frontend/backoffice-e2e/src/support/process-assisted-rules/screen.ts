import { expect, type Locator, type Page } from '@playwright/test';

import type { AssistanceWorld } from '../assistance-service/assistance-world';
import { waitForRequest } from '../process-description/screen';
import { properties, selectNode } from '../process-editor-screen';
import type { RealtimeChannelFake } from '../realtime/realtime-channel';
import { DECISION, openOrderEditor } from './order-process';
import { BRANCH_REQUEST } from './proposals';

export function ruleProposal(page: Page): Locator {
  return page.getByRole('region', { name: 'Proposta' });
}

export function applyRuleButton(page: Page): Locator {
  return page.getByRole('button', { name: 'Aplicar', exact: true });
}

export function ruleCommand(scope: Locator): Locator {
  return scope.getByRole('button', { name: 'Descrever a regra' });
}

export function branchCondition(page: Page): Locator {
  return properties(page).getByLabel('Condição do ramo Alto', { exact: true });
}

interface RuleSession {
  readonly page: Page;
  readonly assistance: AssistanceWorld;
  readonly realtime: RealtimeChannelFake;
}

export interface AskRuleParams extends RuleSession {
  /** Onde estão o comando e a caixa do pedido: o painel de propriedades ou o construtor. */
  readonly scope: Locator;
  readonly text: string;
}

/** Abre o pedido no elemento, escreve e espera o serviço recebê-lo. */
export async function askRule({
  scope,
  text,
  assistance,
  realtime,
}: AskRuleParams) {
  await ruleCommand(scope).click();
  await scope.getByRole('textbox', { name: 'Descreva a regra' }).fill(text);
  await scope.getByRole('button', { name: 'Pedir', exact: true }).click();
  await waitForRequest({ assistance, realtime, count: 1 });
}

/** Abre o editor na decisão e pede a regra do ramo "Alto". */
export async function askBranchRule(session: RuleSession) {
  const { page } = session;
  await openOrderEditor(page);
  await selectNode(page, DECISION);
  await askRule({
    ...session,
    scope: properties(page),
    text: BRANCH_REQUEST,
  });
}

/** Confere o antes e o depois, abrindo "Ver expressão" no ramo e no campo. */
export async function expectExpressions(
  page: Page,
  expected: readonly string[],
) {
  const region = ruleProposal(page);
  await region.getByText('Ver expressão').click();
  await expect(region.getByRole('definition')).toHaveText([...expected]);
}
