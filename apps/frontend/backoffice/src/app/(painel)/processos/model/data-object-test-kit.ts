import type { Graph } from './blocks';
import { block, link } from './test-graph';

/**
 * Uma compra só com o fluxo: Início > Juntar > Conferir > Valor alto? (Sim: Aprovar > Pagar > Fim; Não: volta a Juntar),
 * com um ciclo sem Laço e um prazo preso à tarefa.
 */
export const PLAIN_PURCHASE: Graph = {
  nodes: [
    block({ id: 'start', type: 'start', data: { label: 'Início' } }),
    block({ id: 'merge', type: 'merge', data: { label: 'Juntar' } }),
    block({
      id: 'check',
      type: 'human-task',
      data: {
        label: 'Conferir',
        fields: [
          { id: 'f-1', label: 'Valor', type: 'number', required: false },
        ],
      },
    }),
    block({
      id: 'high',
      type: 'decision',
      data: {
        label: 'Valor alto?',
        branches: [
          { id: 'yes', label: 'Sim' },
          { id: 'no', label: 'Não' },
        ],
      },
    }),
    block({ id: 'approve', type: 'approval', data: { label: 'Aprovar' } }),
    block({ id: 'pay', type: 'automated-task', data: { label: 'Pagar' } }),
    {
      ...block({ id: 'late', type: 'exception', data: { label: 'Atrasou' } }),
      parentId: 'check',
    },
    block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
  ],
  edges: [
    link({ source: 'start', target: 'merge' }),
    link({ source: 'merge', target: 'check' }),
    link({ source: 'check', target: 'high' }),
    link({ source: 'high', target: 'approve', sourceHandle: 'yes' }),
    link({ source: 'high', target: 'merge', sourceHandle: 'no' }),
    link({ source: 'approve', target: 'pay', sourceHandle: 'approved' }),
    link({ source: 'pay', target: 'end' }),
    link({ source: 'late', target: 'end' }),
  ],
};

/** Só os objetos de dados da compra e as ligações deles, que vistas como fluxo abririam atalhos e fechariam ciclos. */
export const PURCHASE_DATA: Graph = {
  nodes: [
    block({
      id: 'order',
      type: 'data-object',
      data: { label: 'Pedido', itemRef: 'pedido' },
    }),
    block({
      id: 'receipts',
      type: 'data-object',
      data: { label: 'Recibos', collection: true },
    }),
  ],
  edges: [
    link({ source: 'start', target: 'order' }),
    link({ source: 'order', target: 'check' }),
    link({ source: 'approve', target: 'order', sourceHandle: 'approved' }),
    link({ source: 'order', target: 'pay' }),
    link({ source: 'pay', target: 'receipts' }),
    link({ source: 'receipts', target: 'end' }),
  ],
};

/** A mesma compra com os objetos de dados, misturados às etapas e às ligações do fluxo. */
export const DOCUMENTED_PURCHASE: Graph = {
  nodes: [...PURCHASE_DATA.nodes, ...PLAIN_PURCHASE.nodes],
  edges: [...PURCHASE_DATA.edges, ...PLAIN_PURCHASE.edges],
};
