import type { StepField } from '@/shared/process/fields';
import type { PlanStep } from '@/shared/process/plan';
import type { BlockData, Graph, GraphEdge, GraphNode } from './blocks';
import { DOCUMENT_VERSION, type Lane, type ProcessDocument } from './document';
import { compilePlan } from './plan-compile';
import { block, link } from './test-graph';

export interface DrawingParams {
  readonly nodes: readonly GraphNode[];
  readonly edges?: readonly GraphEdge[];
  readonly lanes?: readonly Lane[];
}

export function drawing(params: DrawingParams): ProcessDocument {
  const { nodes, edges = [], lanes = [] } = params;
  return { version: DOCUMENT_VERSION, lanes, graph: { nodes, edges } };
}

export const start = block({ id: 'start', type: 'start' });

export interface StepOfParams extends DrawingParams {
  readonly id: string;
}

/** Etapa `id` do roteiro de um desenho que começa com um Início além dos blocos dados. */
export function stepOf(params: StepOfParams): PlanStep | undefined {
  const { id, nodes, edges, lanes } = params;
  const document = drawing({ nodes: [start, ...nodes], edges, lanes });
  return compilePlan(document).steps.find((step) => step.id === id);
}

/** Etapa do bloco num desenho que só tem o Início e ele. */
export function compiled(node: GraphNode): PlanStep | undefined {
  return stepOf({ id: node.id, nodes: [node] });
}

export interface AttachedParams {
  readonly id: string;
  readonly parentId: string;
  readonly data?: Partial<BlockData>;
}

/** Evento de exceção preso ao bloco `parentId`. */
export function exception({ id, parentId, data }: AttachedParams): GraphNode {
  return { ...block({ id, type: 'exception', data }), parentId };
}

export const finance: Lane = {
  id: 'lane-finance',
  name: 'Financeiro',
  width: 256,
};

export const fields: readonly StepField[] = [
  { id: 'amount', label: 'Valor aprovado', type: 'number', required: true },
  {
    id: 'origin',
    label: 'Origem do pedido',
    type: 'choice',
    required: false,
    options: ['Loja', 'Site'],
  },
];

/** Os mesmos campos como o roteiro os leva: com a chave sugerida pelo nome de cada um. */
export const keyedFields: readonly StepField[] = [
  {
    id: 'amount',
    label: 'Valor aprovado',
    type: 'number',
    required: true,
    key: 'valor_aprovado',
  },
  {
    id: 'origin',
    label: 'Origem do pedido',
    type: 'choice',
    required: false,
    options: ['Loja', 'Site'],
    key: 'origem_do_pedido',
  },
];

export const paymentProcess: Graph = {
  nodes: [
    block({ id: 'pay-start', type: 'start' }),
    block({ id: 'pay-check', type: 'task', data: { label: 'Conferir' } }),
    block({ id: 'pay-end', type: 'end', data: { outcome: 'completed' } }),
  ],
  edges: [
    link({ source: 'pay-start', target: 'pay-check' }),
    link({ source: 'pay-check', target: 'pay-end' }),
  ],
};

/** Pedido de compra: análise com prazo e exceção, decisão, subprocesso, mensagem, espera e temporizador. */
export const purchase: ProcessDocument = drawing({
  lanes: [finance],
  nodes: [
    block({
      id: 'start',
      type: 'start',
      data: {
        trigger: 'schedule',
        schedule: { recurrence: 'daily', time: '09:00' },
      },
    }),
    block({
      id: 'review',
      type: 'human-task',
      data: {
        label: 'Analisar pedido',
        description: 'Confere o pedido de compra.',
        laneId: finance.id,
        instructions: 'Compare com o orçamento.',
        expectedResult: 'Pedido analisado.',
        dueIn: { amount: 2, unit: 'days' },
        fields,
      },
    }),
    exception({
      id: 'late',
      parentId: 'review',
      data: {
        label: 'Análise atrasada',
        exceptionTrigger: 'timeout',
        timeout: { amount: 3, unit: 'days' },
        interrupting: false,
      },
    }),
    block({
      id: 'approved',
      type: 'decision',
      data: {
        branches: [
          { id: 'yes', label: 'Sim', condition: 'valor <= 1000' },
          { id: 'no', label: 'Não', description: 'Acima do limite.' },
        ],
        defaultBranchId: 'no',
      },
    }),
    block({
      id: 'payment',
      type: 'subprocess',
      data: { goal: 'Pagar o fornecedor', process: paymentProcess },
    }),
    block({
      id: 'notify',
      type: 'send-message',
      data: { recipient: 'Solicitante', channel: 'email', content: 'Recusa' },
    }),
    block({
      id: 'delivery',
      type: 'wait-event',
      data: { eventName: 'Entrega', deadline: { amount: 2, unit: 'weeks' } },
    }),
    block({
      id: 'cooling',
      type: 'timer',
      data: { timerMode: 'until', until: '2026-12-01T09:00' },
    }),
    block({ id: 'note', type: 'annotation' }),
    block({
      id: 'end',
      type: 'end',
      data: { outcome: 'other', outcomeLabel: 'Compra encerrada' },
    }),
  ],
  edges: [
    link({ source: 'start', target: 'review' }),
    link({ source: 'review', target: 'approved' }),
    link({ source: 'late', target: 'notify' }),
    link({ source: 'approved', target: 'payment', sourceHandle: 'yes' }),
    link({ source: 'approved', target: 'notify', sourceHandle: 'no' }),
    link({ source: 'payment', target: 'delivery' }),
    link({ source: 'notify', target: 'end' }),
    link({ source: 'delivery', target: 'cooling', sourceHandle: 'received' }),
    link({ source: 'delivery', target: 'end', sourceHandle: 'expired' }),
    link({ source: 'cooling', target: 'end' }),
  ],
});

export function purchaseStep(id: string): PlanStep | undefined {
  return compilePlan(purchase).steps.find((step) => step.id === id);
}
