/** Apoio dos specs do Início por evento: o gatilho no editor e o vínculo que deixa a versão começar sozinha. */
import type { Locator, Page } from '@playwright/test';

import {
  bindingItem,
  bindingsField,
  linkProcessByEvent,
  openBoardSettings,
} from './binding-screen';
import { openBoard } from './board-screen';
import { EXAMPLE_PROCESS } from './process-documents';
import { openBlock } from './process-editor-screen';

/** A chave que o painel dá ao primeiro vínculo do processo da base: o nome dele, sem acento e com hífens. */
export const EXAMPLE_BINDING_KEY = 'processo-de-exemplo';
/** O vínculo da versão 1 do processo da base, como a lista o chama. */
export const EXAMPLE_BINDING = `${EXAMPLE_PROCESS}, versão 1`;
/** A coluna em que o cartão de cada evento nasce. */
export const BIRTH_LANE = 'Em andamento';

export interface StartTriggerParams {
  readonly page: Page;
  /** O gatilho, como a lista o chama: "Tempo", "Sinal" ou "Mensagem". */
  readonly trigger: string;
  readonly title: string;
}

/** Abre o editor e dá ao Início da base o nome e o gatilho; devolve as propriedades dele. */
export async function chooseStartTrigger({
  page,
  trigger,
  title,
}: StartTriggerParams): Promise<Locator> {
  const panel = await openBlock({ page, label: 'Início' });
  await panel.getByLabel('Título', { exact: true }).fill(title);
  await panel
    .getByRole('combobox', { name: 'Gatilho', exact: true })
    .selectOption({ label: trigger });
  return panel;
}

/** Vincula, pela configuração do quadro, a versão 1 que só começa por evento; devolve o vínculo na lista. */
export async function linkExampleByEvent(page: Page): Promise<Locator> {
  await openBoard(page);
  const bindings = bindingsField(await openBoardSettings(page));
  await linkProcessByEvent({
    bindings,
    processName: EXAMPLE_PROCESS,
    lane: BIRTH_LANE,
  });
  return bindingItem(bindings, EXAMPLE_BINDING);
}
