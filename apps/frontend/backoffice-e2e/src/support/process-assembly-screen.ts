/** Apoio dos specs que montam um processo pela tela: pôr blocos no canvas, simular e ler o que o rascunho guardou. */
import type { Locator, Page } from '@playwright/test';

import { dragToArea } from '../flow-drag';
import { MAIN_PROCESS_ID } from './process-documents';
import { canvas, port, properties, toolbar } from './process-editor-screen';
import type { ProcessWorld } from './process-service/world';
import { dialog } from './process-workspace-screen';

export interface SavedBlock {
  readonly id: string;
  readonly type: string;
  readonly data: Readonly<Record<string, unknown>>;
}

export interface SavedConnection {
  readonly source: string;
  readonly target: string;
}

interface SavedGraph {
  readonly nodes: readonly SavedBlock[];
  readonly edges: readonly SavedConnection[];
}

function savedGraph(processes: ProcessWorld): SavedGraph {
  const { graph } = JSON.parse(processes.draftText(MAIN_PROCESS_ID)) as {
    readonly graph: SavedGraph;
  };
  return graph;
}

/** O bloco como o rascunho do processo da base o guardou no serviço, pelo nome dele. */
export function savedBlock(processes: ProcessWorld, label: string): SavedBlock {
  const found = savedGraph(processes).nodes.find(
    (node) => node.data.label === label,
  );
  if (found === undefined) {
    throw new Error(`O rascunho salvo não tem o bloco ${label}.`);
  }
  return found;
}

/** Os nomes dos blocos a que o bloco leva, como o rascunho os guardou, em ordem alfabética. */
export function savedTargets(
  processes: ProcessWorld,
  label: string,
): readonly unknown[] {
  const { nodes, edges } = savedGraph(processes);
  const { id } = savedBlock(processes, label);
  const targets = edges
    .filter(({ source }) => source === id)
    .map(({ target }) => target);
  return nodes
    .filter((node) => targets.includes(node.id))
    .map(({ data }) => data.label)
    .sort();
}

export interface BlockOnConnection {
  readonly page: Page;
  /** O bloco de onde a conexão sai. */
  readonly from: string;
  /** O bloco a que ela chega. */
  readonly to: string;
  /** O começo do nome do tipo no seletor. */
  readonly kind: RegExp;
  readonly title: string;
}

/**
 * Insere um bloco no meio da conexão e dá o nome a ele; devolve as propriedades.
 *
 * WHY: o inserido fica ao lado da conexão, e o seguinte cairia em cima dele; em coluna, cada conexão fica à vista.
 */
export async function insertBlock({
  page,
  from,
  to,
  kind,
  title,
}: BlockOnConnection): Promise<Locator> {
  await page.getByRole('button', { name: 'Layout automático' }).click();
  await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
  await page
    .getByLabel(`Inserir bloco na conexão de ${from} para ${to}`)
    .click();
  await dialog(page, 'Inserir bloco na conexão')
    .getByRole('button', { name: kind })
    .click();
  const panel = properties(page);
  await panel.getByLabel('Título', { exact: true }).fill(title);
  return panel;
}

/**
 * Organiza e afasta a vista, deixando o canto superior esquerdo do canvas livre para soltar uma ligação.
 *
 * NOTE: com o processo grande o enquadramento já chega perto do zoom mínimo, e o botão desabilita.
 */
export async function makeRoom(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Layout automático' }).click();
  await page.getByRole('button', { name: 'Ajustar à tela' }).click();
  const zoomOut = page.getByRole('button', { name: 'Diminuir o zoom' });
  for (let step = 0; step < 2; step += 1) {
    if (await zoomOut.isEnabled()) {
      await zoomOut.click();
    }
  }
}

export interface OutputParams {
  readonly page: Page;
  /** O nome da saída ("Saída de Início", "Ramo Sim de Aprovado?"). */
  readonly output: string;
}

/** Solta uma ligação numa área vazia e devolve o seletor, com os tipos que aquela saída aceita. */
export async function openLinkedPicker({
  page,
  output,
}: OutputParams): Promise<Locator> {
  await makeRoom(page);
  await dragToArea({
    page,
    from: port(page, output),
    area: canvas(page),
    offset: { x: 40, y: 40 },
  });
  return dialog(page, 'Criar bloco ligado à saída');
}

/** Abre a simulação do processo que está no editor. */
export async function openSimulation(page: Page): Promise<Locator> {
  await toolbar(page).getByRole('button', { name: 'Simular' }).click();
  return dialog(page, 'Simular o processo');
}
