import { expect, type Locator, type Page } from '@playwright/test';

import type { AssistanceWorld } from '../assistance-service/assistance-world';
import { canvas, nodes } from '../process-editor-screen';
import type { RealtimeChannelFake } from '../realtime/realtime-channel';
import type { D01Part } from './d01-parts';

export const DESCRIBED_PROCESS = 'Pedido de compra descrito';

export function describePanel(page: Page): Locator {
  return page.getByRole('region', { name: 'Descrever processo' });
}

export function proposal(page: Page): Locator {
  return page.getByRole('region', { name: 'Proposta' });
}

export function connections(page: Page): Locator {
  return canvas(page).locator('.react-flow__edge');
}

export function describeButton(page: Page): Locator {
  return page.getByRole('button', { name: 'Descrever processo' });
}

export function applyButton(page: Page): Locator {
  return page.getByRole('button', { name: 'Aplicar ao rascunho' });
}

export function descriptionField(page: Page): Locator {
  return page.getByRole('textbox', { name: 'Descrição do processo' });
}

/** Abre "Descrever processo" e cria o rascunho vazio em que a descrição vai. */
export async function startDescribedProcess(page: Page) {
  await page.goto('/processos');
  await describeButton(page).click();
  const creation = page.getByRole('dialog');
  await creation.getByLabel('Nome do processo').fill(DESCRIBED_PROCESS);
  await creation
    .getByRole('button', { name: 'Criar rascunho e descrever' })
    .click();
  await expect(descriptionField(page)).toBeVisible();
  await expect(nodes(page)).toHaveCount(0);
}

interface RequestedParams {
  readonly assistance: AssistanceWorld;
  readonly realtime: RealtimeChannelFake;
  /** Quantos pedidos o serviço já recebeu, contando este. */
  readonly count: number;
}

/** Espera o pedido chegar ao serviço e a tela passar a acompanhar as sugestões. */
export async function waitForRequest({
  assistance,
  realtime,
  count,
}: RequestedParams) {
  await expect.poll(() => assistance.suggestions.requests().length).toBe(count);
  await realtime.waitUntilWatching('suggestions');
}

interface DeliveryParams {
  readonly page: Page;
  readonly assistance: AssistanceWorld;
  readonly parts: readonly D01Part[];
  /** As partes da rodada anterior, cujo desenho fica no canvas até a nova trazer o primeiro bloco. */
  readonly previous?: readonly D01Part[];
}

/** Entrega uma parte por vez e confere, a cada uma, quantos blocos e ligações o canvas mostra. */
export async function deliverOneByOne({
  page,
  assistance,
  parts,
  previous = [],
}: DeliveryParams) {
  const keptBlocks = previous.filter((part) => part.addsBlock).length;
  const keptLinks = previous.filter((part) => part.addsConnection).length;
  let blocks = 0;
  let links = 0;
  for (const { part, addsBlock, addsConnection } of parts) {
    await assistance.suggestions.deliver(part);
    blocks += addsBlock ? 1 : 0;
    links += addsConnection ? 1 : 0;
    const drawn = blocks > 0;
    await expect(nodes(page)).toHaveCount(drawn ? blocks : keptBlocks);
    await expect(connections(page)).toHaveCount(drawn ? links : keptLinks);
  }
}

/** Entrega a rodada e encerra o pedido. */
export async function deliverRound({
  page,
  assistance,
  parts,
  previous,
}: DeliveryParams) {
  await deliverOneByOne({ page, assistance, parts, previous });
  await assistance.suggestions.finish();
}
