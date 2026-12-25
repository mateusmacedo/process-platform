/** A amostra dos specs da correlação por contexto: a chave do pedido, que sai do dado dele, e duas esperas da mensagem. */
import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import type { ProcessRuns } from './execution/process-runs';
import type { JsonObject } from './execution/records';
import {
  CORRELATION_DECLARATIONS,
  NUMBER_PROPERTY_ID,
  ORDER_KEY_ID,
} from './process-correlation';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessWorld } from './process-service/world';

export const CONTEXT_PROCESS_ID = 'process-context';
export const ORDER_ID = 'order';
export const ORDER_STEP = 'Pedido';
export const CHARGE_STEP = 'Esperar para cobrar';
export const SEPARATE_STEP = 'Esperar para separar';
export const FINISH_STEP = 'Encerrar o pedido';
/** O dado de onde o processo tira o número do pedido. */
export const NUMBER_PATH = 'etapas.pedido.numero';

const NUMBER_FIELD_ID = 'f-number';
const CARD_ID = 'item-4';

/** As definições de `CORRELATION_DECLARATIONS` com a assinatura da chave "Pedido", que lê o número do pedido dos dados. */
export const CONTEXT_DECLARATIONS: JsonObject = {
  ...CORRELATION_DECLARATIONS,
  correlationSubscriptions: [
    {
      id: 'subscription-order',
      correlationKeyRef: ORDER_KEY_ID,
      bindings: [
        {
          id: 'binding-number',
          correlationPropertyRef: NUMBER_PROPERTY_ID,
          dataPath: NUMBER_PATH,
        },
      ],
    },
  ],
};

const NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: ORDER_ID,
    type: 'human-task',
    position: { x: 0, y: 120 },
    data: {
      label: ORDER_STEP,
      role: 'Solicitante',
      key: 'pedido',
      fields: [
        {
          id: NUMBER_FIELD_ID,
          label: 'Número',
          key: 'numero',
          type: 'number',
          required: true,
        },
      ],
    },
  },
  {
    id: 'valid',
    type: 'decision',
    position: { x: 20, y: 280 },
    data: {
      label: 'Número válido?',
      automatic: true,
      branches: [
        { id: 'yes', label: 'Sim', condition: `${NUMBER_PATH} > 0` },
        { id: 'no', label: 'Não' },
      ],
      defaultBranchId: 'no',
    },
  },
  {
    id: 'split',
    type: 'parallel-split',
    position: { x: 20, y: 440 },
    data: {
      label: 'Em paralelo',
      branches: [
        { id: 'charging', label: 'Cobrança' },
        { id: 'separating', label: 'Separação' },
      ],
    },
  },
  {
    id: 'charge',
    type: 'receive-task',
    position: { x: -160, y: 600 },
    data: { label: CHARGE_STEP, messageRef: 'm-order' },
  },
  {
    id: 'separate',
    type: 'receive-task',
    position: { x: 160, y: 600 },
    data: { label: SEPARATE_STEP, messageRef: 'm-order' },
  },
  {
    id: 'join',
    type: 'parallel-join',
    position: { x: 20, y: 760 },
    data: { label: 'Juntar', pairId: 'split' },
  },
  {
    id: 'finish',
    type: 'task',
    position: { x: 0, y: 920 },
    data: { label: FINISH_STEP },
  },
  endNode({ x: 40, y: 1060 }),
];

const EDGES = [
  connect({ source: 'start', target: ORDER_ID }),
  connect({ source: ORDER_ID, target: 'valid' }),
  connect({ source: 'valid', target: 'split', sourceHandle: 'yes' }),
  connect({ source: 'valid', target: ORDER_ID, sourceHandle: 'no' }),
  connect({ source: 'split', target: 'charge', sourceHandle: 'charging' }),
  connect({ source: 'split', target: 'separate', sourceHandle: 'separating' }),
  connect({ source: 'charge', target: 'join' }),
  connect({ source: 'separate', target: 'join' }),
  connect({ source: 'join', target: 'finish' }),
  connect({ source: 'finish', target: 'end' }),
];

export interface ContextSeeding {
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
}

/**
 * Início > "Pedido" (com o número) > "Número válido?" (o número que não é maior que zero volta ao pedido) > "Esperar para
 * cobrar" e "Esperar para separar", em paralelo, as duas à espera da `pedido.recebido` > "Encerrar o pedido" > Fim.
 * Publicado na versão 1, com o vínculo no quadro da base.
 */
export function seedContextProcess({ board, processes }: ContextSeeding): void {
  const document = {
    ...draftDocument({ nodes: NODES, edges: EDGES }),
    declarations: CONTEXT_DECLARATIONS,
  };
  processes.seed({
    id: CONTEXT_PROCESS_ID,
    name: 'Pedido por contexto',
    draft: document,
    versions: [{ document }],
  });
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: CONTEXT_PROCESS_ID },
  });
}

export interface ContextRunStart {
  readonly runs: ProcessRuns;
  /** Os números informados no "Pedido", um por passagem; o que volta ao pedido é o que não é maior que zero. */
  readonly numbers?: readonly number[];
}

/** Começa a execução no "Item 4" e conclui o "Pedido" com cada número dado; sem nenhum, ela fica parada nele. */
export function startContextRun({
  runs,
  numbers = [],
}: ContextRunStart): string {
  const corrections = numbers.filter((number) => number <= 0);
  const wait = { kind: 'message' } as const;
  runs.script({
    processId: CONTEXT_PROCESS_ID,
    stops: [
      ...corrections.map(() => [ORDER_ID]),
      [ORDER_ID],
      [
        { step: 'charge', wait },
        { step: 'separate', wait },
      ],
      ['finish'],
    ],
  });
  const runId = runs.startOnCard({
    cardId: CARD_ID,
    bindingKey: CONTEXT_PROCESS_ID,
  });
  for (const number of numbers) {
    completeOrder({ runs, number });
  }
  return runId;
}

export interface OrderCompletion {
  readonly runs: ProcessRuns;
  readonly number: number;
}

/** Outra pessoa conclui o "Pedido" aberto com o número dado. */
export function completeOrder({ runs, number }: OrderCompletion): void {
  runs.completeElsewhere({
    taskId: runs.taskIdOf({ cardId: CARD_ID, stepName: ORDER_STEP }),
    values: { [NUMBER_FIELD_ID]: number },
  });
}
