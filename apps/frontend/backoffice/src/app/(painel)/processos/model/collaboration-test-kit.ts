import type { MessageFlowSide, NodeType } from '@/shared/api/process-contract';

import { BLOCK_SPECS } from './block-specs';
import type { BlockKind, Graph } from './blocks';
import type { Collaboration } from './collaboration';
import { block } from './test-graph';

/** De que lado cada tipo fica, igual ao golden do serviço (`apps/backend/process/src/test/resources/node-types.json`). */
const SIDE_BY_KIND: Readonly<Record<BlockKind, MessageFlowSide>> = {
  start: 'target',
  'wait-event': 'target',
  'throw-event': 'source',
  timer: 'none',
  exception: 'target',
  end: 'source',
  task: 'both',
  'human-task': 'both',
  approval: 'both',
  'automated-task': 'both',
  'script-task': 'both',
  'send-message': 'both',
  'receive-task': 'both',
  subprocess: 'both',
  decision: 'none',
  'event-gateway': 'none',
  merge: 'none',
  'inclusive-split': 'none',
  'inclusive-join': 'none',
  'parallel-split': 'none',
  'parallel-join': 'none',
  loop: 'none',
  'for-each': 'both',
  annotation: 'none',
  'data-object': 'none',
};

/** O catálogo de nós do serviço no que a colaboração lê dele. */
export function nodeTypesWithSides(): NodeType[] {
  return BLOCK_SPECS.map(({ kind }) => ({
    kind,
    inputLimit: null,
    outputMode: 'single',
    ports: [],
    fields: [],
    eventDefinitionTypes: [],
    messageFlowSide: SIDE_BY_KIND[kind],
  }));
}

/** Início, uma etapa, uma decisão, um subprocesso com uma etapa dentro e o Fim. */
export const SHOP_GRAPH: Graph = {
  nodes: [
    block({ id: 'inicio', type: 'start', data: { label: 'Pedido chegou' } }),
    block({ id: 'enviar', type: 'task', data: { label: 'Enviar pedido' } }),
    block({ id: 'decidir', type: 'decision', data: { label: 'Tem estoque?' } }),
    block({
      id: 'receber',
      type: 'subprocess',
      data: {
        label: 'Receber',
        process: {
          nodes: [
            block({
              id: 'conferir',
              type: 'task',
              data: { label: 'Conferir' },
            }),
          ],
          edges: [],
        },
      },
    }),
    block({ id: 'fim', type: 'end', data: { label: 'Comprado' } }),
  ],
  edges: [],
};

/** A loja, que é o próprio processo, um fornecedor sem processo e um pedido da loja para ele. */
export const SHOP_COLLABORATION: Collaboration = {
  id: 'col-compra',
  name: 'Compra com o fornecedor',
  participants: [
    { id: 'p-loja', name: 'Loja', processRef: { self: true } },
    {
      id: 'p-fornecedor',
      name: 'Fornecedor',
      partnerEntityRefs: ['pe-aurora'],
      partnerRoleRefs: ['pr-banco'],
    },
  ],
  messageFlows: [
    {
      id: 'mf-pedido',
      name: 'Pedido',
      sourceRef: { participantRef: 'p-loja', elementRef: 'enviar' },
      targetRef: { participantRef: 'p-fornecedor' },
    },
  ],
};
