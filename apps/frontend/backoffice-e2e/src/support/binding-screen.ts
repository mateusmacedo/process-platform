import { expect, type Locator, type Page } from '@playwright/test';

/** Abre a janela "Configurar quadro" do quadro aberto. */
export async function openBoardSettings(page: Page): Promise<Locator> {
  await page.getByRole('button', { name: 'Configurar quadro' }).click();
  const settings = page.getByRole('dialog', { name: 'Configurar quadro' });
  await expect(settings).toBeVisible();
  return settings;
}

/** A seção "Processos vinculados" da janela "Configurar quadro". */
export function bindingsField(settings: Locator): Locator {
  return settings.getByRole('group', { name: 'Processos vinculados' });
}

/** O vínculo em uso na lista, pelo título dele ("<processo>, versão <n>"). */
export function bindingItem(bindings: Locator, title: string): Locator {
  return bindings.getByRole('listitem').filter({ hasText: title });
}

/** O marco da versão e a coluna para onde ele leva o card. */
export interface MilestoneChoice {
  readonly name: string;
  readonly lane: string;
}

export interface LinkByEventParams {
  readonly bindings: Locator;
  /** O processo cuja versão em uso só começa por evento. */
  readonly processName: string;
  /** A coluna em que o cartão de cada evento nasce. */
  readonly lane: string;
}

/** Abre "Vincular processo", escolhe o processo, que já vem por evento, e a coluna em que o cartão nasce, e ativa. */
export async function linkProcessByEvent({
  bindings,
  processName,
  lane,
}: LinkByEventParams): Promise<void> {
  await bindings.getByRole('button', { name: 'Vincular processo' }).click();
  const form = bindings.getByRole('group', { name: 'Vínculo novo' });
  await form
    .getByLabel('Processo', { exact: true })
    .selectOption({ label: processName });
  await expect(form.getByLabel('O que começa o processo')).toHaveValue('event');
  await form
    .getByLabel('Coluna em que o cartão nasce')
    .selectOption({ label: lane });
  await form.getByRole('button', { name: 'Ativar vínculo' }).click();
  await expect(form).toBeHidden();
}

export interface LinkProcessParams {
  readonly bindings: Locator;
  readonly triggerLane: string;
  readonly processName: string;
  readonly milestone?: MilestoneChoice;
  /** As colunas que o vínculo protege. */
  readonly guardedLanes?: readonly string[];
  /** O que o marco faz com a coluna cheia, pelo rótulo ("Esperar uma vaga" ou "Passar do limite"); sem ele, o proposto. */
  readonly atCapacity?: string;
}

/**
 * Abre "Vincular processo", escolhe a coluna de início, o processo, o marco, o que ele faz com a coluna cheia e as
 * colunas protegidas, e ativa.
 */
export async function linkProcess({
  bindings,
  triggerLane,
  processName,
  milestone,
  guardedLanes = [],
  atCapacity,
}: LinkProcessParams): Promise<void> {
  await bindings.getByRole('button', { name: 'Vincular processo' }).click();
  const form = bindings.getByRole('group', { name: 'Vínculo novo' });
  await form
    .getByLabel('Coluna de início')
    .selectOption({ label: triggerLane });
  await form
    .getByLabel('Processo', { exact: true })
    .selectOption({ label: processName });
  if (milestone !== undefined) {
    await form
      .getByLabel(`Marco ${milestone.name}: coluna de destino`)
      .selectOption({ label: milestone.lane });
  }
  if (atCapacity !== undefined) {
    await form
      .getByLabel('Quando a coluna do marco estiver cheia')
      .selectOption({ label: atCapacity });
  }
  for (const lane of guardedLanes) {
    await form.getByRole('checkbox', { name: `Proteger ${lane}` }).check();
  }
  await form.getByRole('button', { name: 'Ativar vínculo' }).click();
  await expect(form).toBeHidden();
}
