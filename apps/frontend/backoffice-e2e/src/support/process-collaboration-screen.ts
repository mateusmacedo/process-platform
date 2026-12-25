import { expect, type Locator, type Page } from '@playwright/test';

import { EXAMPLE_PROCESS } from './process-documents';
import { dialog } from './process-workspace-screen';

const COLLABORATION_TAB = 'Colaboração';
/** Mais do que os controles que a janela das definições tem nos testes. */
const MAX_TABS = 80;

export function definitionsButton(page: Page): Locator {
  return page.getByRole('button', { name: /^Definições/ });
}

/** A janela das definições do processo. */
export function definitionsWindow(page: Page): Locator {
  return dialog(page, 'Definições do processo');
}

export function collaborationTab(page: Page): Locator {
  return definitionsWindow(page).getByRole('tab', { name: COLLABORATION_TAB });
}

/** Abre as definições na aba "Colaboração". */
export async function openCollaboration(page: Page): Promise<Locator> {
  await definitionsButton(page).click();
  await collaborationTab(page).click();
  await expect(collaborationTab(page)).toHaveAttribute('aria-selected', 'true');
  return definitionsWindow(page);
}

export async function closeDefinitions(page: Page) {
  const window = definitionsWindow(page);
  await window.getByRole('button', { name: 'Fechar', exact: true }).click();
  await expect(window).toBeHidden();
}

/** Um participante da aba, pelo nome dele. */
export function participantCard(page: Page, name: string): Locator {
  return definitionsWindow(page).getByRole('region', {
    name: `Participante: ${name}`,
    exact: true,
  });
}

/** Um fluxo de mensagem da aba, pelo nome dele. */
export function flowCard(page: Page, name: string): Locator {
  return definitionsWindow(page).getByRole('region', {
    name: `Fluxo de mensagem: ${name}`,
    exact: true,
  });
}

export interface FlowEndParams {
  readonly page: Page;
  /** O nome do fluxo. */
  readonly flow: string;
  readonly end: 'Origem' | 'Destino';
}

/** Os campos de uma ponta do fluxo. */
export function flowEnd({ page, flow, end }: FlowEndParams): Locator {
  return flowCard(page, flow).getByRole('group', { name: end, exact: true });
}

export function nameField(card: Locator): Locator {
  return card.getByLabel('Nome', { exact: true });
}

export interface RenameParams {
  readonly page: Page;
  readonly from: string;
  readonly to: string;
}

export async function renameParticipant({ page, from, to }: RenameParams) {
  await nameField(participantCard(page, from)).fill(to);
  await expect(participantCard(page, to)).toBeVisible();
}

/** Troca o nome do participante que é o próprio processo, que nasce junto do primeiro com o nome do processo aberto. */
export function renameOwnParticipant(page: Page, name: string) {
  return renameParticipant({ page, from: EXAMPLE_PROCESS, to: name });
}

/** Cria o participante, com o nome que o painel sugere trocado pelo dado. */
export async function addParticipant(page: Page, name: string) {
  const window = definitionsWindow(page);
  await window.getByRole('button', { name: 'Novo participante' }).click();
  const created = window
    .getByRole('region', { name: /^Participante: Participante \d+$/ })
    .last();
  await nameField(created).fill(name);
  await expect(participantCard(page, name)).toBeVisible();
}

/** Cria o fluxo de mensagem com o nome dado, da borda do primeiro participante para a do segundo. */
export async function addMessageFlow(page: Page, name: string) {
  const window = definitionsWindow(page);
  await window.getByRole('button', { name: 'Novo fluxo de mensagem' }).click();
  const created = window
    .getByRole('region', { name: /^Fluxo de mensagem: Fluxo \d+$/ })
    .last();
  await nameField(created).fill(name);
  await expect(flowCard(page, name)).toBeVisible();
}

export interface TabToParams {
  readonly page: Page;
  readonly control: Locator;
  /** `Shift+Tab` anda para trás. */
  readonly key?: 'Tab' | 'Shift+Tab';
}

/** Anda pela janela com o Tab até o controle, como quem não usa o mouse; falha quando o Tab não chega a ele. */
export async function tabTo({ page, control, key = 'Tab' }: TabToParams) {
  await expect(control).toBeVisible();
  const focused = control.and(page.locator(':focus'));
  for (let step = 0; step < MAX_TABS; step += 1) {
    if ((await focused.count()) > 0) {
      break;
    }
    await page.keyboard.press(key);
  }
  await expect(control).toBeFocused();
}

/** Troca o texto do campo focado pelo teclado. */
export async function typeOver(page: Page, text: string) {
  await page.keyboard.press('ControlOrMeta+a');
  await page.keyboard.type(text);
}
