/**
 * O processo da entrega montado pela tela, a partir do processo da base do e2e: "Primeira etapa", o marco da separação,
 * a espera de dois dias, a espera do pagamento e o Fim que encerra tudo.
 */
import type { Locator, Page } from '@playwright/test';

import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import type { ProcessRuns } from './execution/process-runs';
import { MAIN_PROCESS_ID } from './process-documents';
import { openBlock, properties, toolbar } from './process-editor-screen';
import {
  FLOW_EVENTS_CARD_ID,
  MILESTONE,
  PAYMENT_MESSAGE,
  PAYMENT_STEP,
  TIMER_STEP,
} from './process-flow-events';
import type { ProcessWorld } from './process-service/world';
import { dialog, saveDraft } from './process-workspace-screen';

const FIRST_STEP_ID = 'task-1';
const FIRST_STEP = 'Primeira etapa';
const MILESTONE_STEP = 'Avisar a separação';
/** O Fim com término do processo montado. */
export const DELIVERED_END = 'Pedido entregue';

interface SavedBlock {
  readonly id: string;
  readonly data: Readonly<Record<string, unknown>>;
}

/** O bloco como o rascunho o guardou no serviço, pelo nome dele. */
function savedBlock(processes: ProcessWorld, label: string): SavedBlock {
  const { graph } = JSON.parse(processes.draftText(MAIN_PROCESS_ID)) as {
    readonly graph: { readonly nodes: readonly SavedBlock[] };
  };
  const found = graph.nodes.find((node) => node.data.label === label);
  if (found === undefined) {
    throw new Error(`O rascunho salvo não tem o bloco ${label}.`);
  }
  return found;
}

export interface DeliveryBlocks {
  readonly milestone: SavedBlock;
  readonly timer: SavedBlock;
  readonly payment: SavedBlock;
  readonly end: SavedBlock;
}

/** Os blocos montados, como o serviço os guardou. */
export function savedDelivery(processes: ProcessWorld): DeliveryBlocks {
  return {
    milestone: savedBlock(processes, MILESTONE_STEP),
    timer: savedBlock(processes, TIMER_STEP),
    payment: savedBlock(processes, PAYMENT_STEP),
    end: savedBlock(processes, DELIVERED_END),
  };
}

interface BlockBeforeEnd {
  readonly page: Page;
  /** O bloco que hoje leva ao Fim. */
  readonly after: string;
  /** O começo do nome do tipo no seletor. */
  readonly kind: RegExp;
  readonly title: string;
}

/**
 * Insere um bloco entre o último e o Fim e dá o nome a ele; devolve as propriedades.
 *
 * WHY: o inserido fica ao lado da conexão, e o seguinte cairia em cima dele; em coluna, cada conexão fica à vista.
 */
async function insertBeforeEnd({
  page,
  after,
  kind,
  title,
}: BlockBeforeEnd): Promise<Locator> {
  await page.getByRole('button', { name: 'Layout automático' }).click();
  await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
  await page
    .getByLabel(`Inserir bloco na conexão de ${after} para Fim`)
    .click();
  await dialog(page, 'Inserir bloco na conexão')
    .getByRole('button', { name: kind })
    .click();
  const panel = properties(page);
  await panel.getByLabel('Título', { exact: true }).fill(title);
  return panel;
}

async function addMilestone(page: Page): Promise<void> {
  const panel = await insertBeforeEnd({
    page,
    after: FIRST_STEP,
    kind: /^Lançar evento/,
    title: MILESTONE_STEP,
  });
  await panel.getByLabel('Marco do quadro').fill(MILESTONE);
}

async function addTwoDaysWait(page: Page): Promise<void> {
  const panel = await insertBeforeEnd({
    page,
    after: MILESTONE_STEP,
    kind: /^Temporizador/,
    title: TIMER_STEP,
  });
  await panel.getByLabel('Unidade de duração').selectOption({ label: 'dias' });
  await panel.getByLabel('Duração', { exact: true }).fill('2');
}

async function addPaymentWait(page: Page): Promise<void> {
  const panel = await insertBeforeEnd({
    page,
    after: TIMER_STEP,
    kind: /^Aguardar evento/,
    title: PAYMENT_STEP,
  });
  await panel.getByRole('button', { name: 'Adicionar mensagem' }).click();
  await panel
    .getByRole('combobox', { name: 'Mensagem 1', exact: true })
    .selectOption({ label: PAYMENT_MESSAGE });
}

/** Monta o processo no editor já aberto e salva o rascunho; o Fim é marcado depois de reabrir o que foi salvo. */
export async function buildDelivery(page: Page): Promise<void> {
  await addMilestone(page);
  await addTwoDaysWait(page);
  await addPaymentWait(page);
  await saveDraft(page);
  const end = await openBlock({ page, label: 'Fim' });
  await end.getByRole('button', { name: 'Encerrar tudo' }).click();
  await end.getByLabel('Título', { exact: true }).fill(DELIVERED_END);
  await saveDraft(page);
}

export interface DeliveryRunStart {
  readonly board: BoardWorld;
  readonly runs: ProcessRuns;
  readonly blocks: DeliveryBlocks;
  readonly dueAt: string;
}

/**
 * Começa no "Item 4" a execução da versão publicada e conclui a "Primeira etapa": o marco leva o cartão à coluna
 * "Concluído", e a execução para na espera de dois dias.
 */
export function startDelivery({
  board,
  runs,
  blocks,
  dueAt,
}: DeliveryRunStart): string {
  seedBinding({
    board,
    binding: {
      triggerColumnId: 'doing',
      processId: MAIN_PROCESS_ID,
      milestones: [{ milestone: MILESTONE, columnId: 'done' }],
    },
  });
  runs.script({
    processId: MAIN_PROCESS_ID,
    stops: [
      [FIRST_STEP_ID],
      [{ step: blocks.milestone.id, milestone: MILESTONE }],
      [{ step: blocks.timer.id, wait: { kind: 'time', dueAt } }],
      [{ step: blocks.payment.id, wait: { kind: 'message' } }],
    ],
    termination: { step: blocks.end.id, name: DELIVERED_END },
  });
  const cardId = FLOW_EVENTS_CARD_ID;
  const runId = runs.startOnCard({ cardId, bindingKey: MAIN_PROCESS_ID });
  runs.completeElsewhere({
    taskId: runs.taskIdOf({ cardId, stepName: FIRST_STEP }),
    values: {},
  });
  return runId;
}
