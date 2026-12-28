import { expect, type Locator, type Page } from '@playwright/test';

import { cardSection, openCard } from './board-screen';
import { dialog } from './process-workspace-screen';

/** A seção "Processo" do painel do card, lida do `run`. */
export function processSection(details: Locator): Locator {
  return cardSection(details, 'Processo');
}

export interface RunStepParams {
  readonly section: Locator;
  /** O nome da etapa em curso, como o `run` o devolve. */
  readonly name: string;
}

/** Uma etapa em curso da execução do card, pelo nome dela. */
export function runStep({ section, name }: RunStepParams): Locator {
  return section.getByRole('listitem').filter({
    has: section.page().getByText(name, { exact: true }),
  });
}

/** O título da situação do processo do card, como "Aguardando sua decisão" ou "Processo pausado". */
export function situationTitle(section: Locator, title: string): Locator {
  return section.getByText(title, { exact: true });
}

export interface DecisionDialogParams {
  readonly page: Page;
  readonly stepName: string;
}

/** A janela de decisão da etapa, aberta por "Decidir a etapa" ou "Decidir". */
export function decisionDialog({
  page,
  stepName,
}: DecisionDialogParams): Locator {
  return dialog(page, `Decidir: ${stepName}`);
}

export interface OpenDecisionParams {
  readonly page: Page;
  readonly section: Locator;
  readonly stepName: string;
}

/** Abre a janela de decisão da etapa em curso pelo botão dela na seção do card. */
export async function openStepDecision({
  page,
  section,
  stepName,
}: OpenDecisionParams): Promise<Locator> {
  await runStep({ section, name: stepName })
    .getByRole('button', { name: 'Decidir a etapa' })
    .click();
  const dialog = decisionDialog({ page, stepName });
  await expect(dialog).toBeVisible();
  return dialog;
}

/** Abre a decisão da etapa que não pede dados e a conclui, esperando a janela fechar. */
export async function completeStep(params: OpenDecisionParams): Promise<void> {
  const dialog = await openStepDecision(params);
  await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
  await expect(dialog).toBeHidden();
}

export interface StartLinkedParams {
  readonly section: Locator;
  /** O vínculo como a lista o mostra: "<processo>, versão <n>". */
  readonly binding: string;
}

/** Inicia à mão, na seção do card, o processo de um vínculo do quadro. */
export async function startLinkedProcess({
  section,
  binding,
}: StartLinkedParams): Promise<void> {
  await section
    .getByLabel('Iniciar um processo vinculado')
    .selectOption({ label: binding });
  await section.getByRole('button', { name: 'Iniciar processo' }).click();
}

export interface OpenProcessParams {
  readonly page: Page;
  readonly cardTitle: string;
}

/** Abre o card e devolve a seção "Processo" do painel dele. */
export async function openCardProcess({
  page,
  cardTitle,
}: OpenProcessParams): Promise<Locator> {
  return processSection(await openCard(page, cardTitle));
}
