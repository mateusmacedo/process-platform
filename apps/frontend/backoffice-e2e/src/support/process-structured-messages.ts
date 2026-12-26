/** A amostra do spec das tarefas de mensagem: um pedido com objeto e lista de objetos, que o processo recebe e encaminha. */
import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import type { ProcessRuns } from './execution/process-runs';
import { connect, draftDocument, endNode, startNode } from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const STRUCTURED_PROCESS_ID = 'process-structured-messages';
export const RECEIVE_ID = 'receive';
export const RECEIVE_STEP = 'Receber o pedido';
const CHECK_ID = 'check';
export const CHECK_STEP = 'Conferir o pedido';
export const FORWARD_ID = 'forward';
export const FORWARD_STEP = 'Encaminhar o pedido';
export const ORDER_MESSAGE = 'pedido.recebido';
const CARD_ID = 'item-4';

const ORDER_STRUCTURE = {
  type: 'object',
  properties: {
    numero: { type: 'number', title: 'Número' },
    cliente: {
      type: 'object',
      title: 'Cliente',
      properties: {
        nome: { type: 'string', title: 'Nome' },
        cidade: { type: 'string', title: 'Cidade' },
      },
      required: ['nome'],
    },
    itens: {
      type: 'array',
      title: 'Itens',
      items: {
        type: 'object',
        properties: {
          produto: { type: 'string', title: 'Produto' },
          quantidade: { type: 'number', title: 'Quantidade' },
        },
        required: ['produto'],
      },
    },
  },
  required: ['numero'],
};

const DECLARATIONS = {
  typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
  itemDefinitions: [{ id: 'pedido', structure: ORDER_STRUCTURE }],
  errors: [],
  messages: [
    { id: 'm-order', name: ORDER_MESSAGE, itemRef: 'pedido' },
    { id: 'm-forward', name: 'pedido.encaminhado', itemRef: 'pedido' },
  ],
  eventDefinitions: [],
};

/**
 * Início > "Receber o pedido" > "Conferir o pedido" > "Encaminhar o pedido" > Fim, só no rascunho. O recebimento ainda não
 * tem a chave dos dados, e o envio só leva o número.
 */
export function structuredMessagesProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      {
        id: RECEIVE_ID,
        type: 'receive-task',
        position: { x: 0, y: 120 },
        data: { label: RECEIVE_STEP, messageRef: 'm-order' },
      },
      {
        id: CHECK_ID,
        type: 'human-task',
        position: { x: 0, y: 260 },
        data: { label: CHECK_STEP },
      },
      {
        id: FORWARD_ID,
        type: 'send-message',
        position: { x: 0, y: 400 },
        data: {
          label: FORWARD_STEP,
          messageRef: 'm-forward',
          inputMappings: [
            {
              id: 'input-numero',
              key: 'numero',
              expression: 'etapas.origem.numero',
            },
          ],
        },
      },
      endNode({ x: 40, y: 540 }),
    ],
    edges: [
      connect({ source: 'start', target: RECEIVE_ID }),
      connect({ source: RECEIVE_ID, target: CHECK_ID }),
      connect({ source: CHECK_ID, target: FORWARD_ID }),
      connect({ source: FORWARD_ID, target: 'end' }),
    ],
  });
  return {
    id: STRUCTURED_PROCESS_ID,
    name: 'Pedido estruturado',
    draft: { ...document, declarations: DECLARATIONS },
  };
}

export interface StructuredRunStart {
  readonly board: BoardWorld;
  readonly runs: ProcessRuns;
}

/** Começa a execução da versão 1 no "Item 4", à espera do pedido; depois dele vem a conferência e, dela, o fim. */
export function startStructuredRun({ board, runs }: StructuredRunStart) {
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: STRUCTURED_PROCESS_ID },
  });
  runs.script({
    processId: STRUCTURED_PROCESS_ID,
    stops: [[{ step: RECEIVE_ID, wait: { kind: 'message' } }], [CHECK_ID]],
  });
  return runs.startOnCard({
    cardId: CARD_ID,
    bindingKey: STRUCTURED_PROCESS_ID,
  });
}
