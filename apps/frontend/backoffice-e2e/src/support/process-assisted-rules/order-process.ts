import type { Page } from '@playwright/test';

import {
  connect,
  type DraftNode,
  endNode,
  processWithDraft,
  startNode,
} from '../process-drafts';
import { openEditor } from '../process-editor-screen';
import type { ProcessWorld } from '../process-service/world';

const PROCESS_ID = 'process-assisted-rules';

export const BOARD_STEP = 'Aprovar na diretoria';
export const DECISION = 'Valor alto?';
export const REQUEST_STEP = 'Pedido';

export interface OrderProcessParams {
  readonly processes: ProcessWorld;
  /** A condição já gravada no ramo "Alto"; sem ela, o ramo não tem regra. */
  readonly condition?: string;
  /** A justificativa só aparece, e é obrigatória, quando há urgência. */
  readonly urgentReason?: boolean;
}

function reasonRule(urgentReason: boolean) {
  return urgentReason
    ? { required: true, visibleWhen: 'formulario.urgente == true' }
    : { required: false };
}

function requestNode(urgentReason: boolean): DraftNode {
  return {
    id: 'order',
    type: 'human-task',
    position: { x: 0, y: 120 },
    data: {
      label: REQUEST_STEP,
      role: 'Solicitante',
      fields: [
        { id: 'f-valor', label: 'Valor', type: 'number', required: true },
        {
          id: 'f-urgente',
          label: 'Urgente',
          type: 'checkbox',
          required: false,
        },
        {
          id: 'f-justificativa',
          label: 'Justificativa',
          type: 'long-text',
          ...reasonRule(urgentReason),
        },
      ],
    },
  };
}

function decisionNode(condition: string | undefined): DraftNode {
  return {
    id: 'range',
    type: 'decision',
    position: { x: 20, y: 300 },
    data: {
      label: DECISION,
      automatic: true,
      branches: [
        { id: 'alto', label: 'Alto', ...(condition ? { condition } : {}) },
        { id: 'baixo', label: 'Baixo' },
      ],
      defaultBranchId: 'baixo',
    },
  };
}

function orderNodes({
  condition,
  urgentReason = false,
}: Omit<OrderProcessParams, 'processes'>): readonly DraftNode[] {
  return [
    startNode({ x: 40, y: 0 }),
    requestNode(urgentReason),
    decisionNode(condition),
    {
      id: 'board',
      type: 'human-task',
      position: { x: -220, y: 480 },
      data: { label: BOARD_STEP, role: 'Diretoria' },
    },
    {
      id: 'buy',
      type: 'human-task',
      position: { x: 220, y: 480 },
      data: { label: 'Comprar', role: 'Compras' },
    },
    endNode({ x: -180, y: 660 }),
    {
      id: 'end-buy',
      type: 'end',
      position: { x: 260, y: 660 },
      data: { label: 'Comprado', outcome: 'completed' },
    },
  ];
}

/** Pedido > Valor alto? > Alto: Aprovar na diretoria; Baixo (padrão): Comprar. A decisão segue sozinha. */
export function seedOrderProcess({ processes, ...shape }: OrderProcessParams) {
  processes.seed(
    processWithDraft({
      id: PROCESS_ID,
      name: 'Pedido com regra assistida',
      draft: {
        nodes: orderNodes(shape),
        edges: [
          connect({ source: 'start', target: 'order' }),
          connect({ source: 'order', target: 'range' }),
          connect({ source: 'range', target: 'board', sourceHandle: 'alto' }),
          connect({ source: 'range', target: 'buy', sourceHandle: 'baixo' }),
          connect({ source: 'board', target: 'end' }),
          connect({ source: 'buy', target: 'end-buy' }),
        ],
      },
    }),
  );
}

export async function openOrderEditor(page: Page) {
  await openEditor(page, {
    address: `/processos?processo=${PROCESS_ID}`,
    block: BOARD_STEP,
  });
}
