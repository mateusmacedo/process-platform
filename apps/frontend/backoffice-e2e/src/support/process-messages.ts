/** A amostra dos specs das mensagens: uma tarefa que recebe um pedido e uma atividade que outra mensagem interrompe. */
import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import { ERP_CONNECTION } from './connection-seeds';
import type { ProcessRuns } from './execution/process-runs';
import type { JsonObject } from './execution/records';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed, ProcessWorld } from './process-service/world';

export const MESSAGES_PROCESS_ID = 'process-messages';
export const RECEIVE_ID = 'receive';
export const RECEIVE_STEP = 'Receber o pedido';
export const REGISTER_ID = 'register';
export const REGISTER_STEP = 'Registrar no ERP';
export const CHECK_ID = 'check';
export const CHECK_STEP = 'Conferir o registro';
export const ORDER_MESSAGE = 'pedido.recebido';
export const CANCEL_MESSAGE = 'pedido.cancelado';
/** A borda que interrompe o registro com a `pedido.cancelado`. */
export const CANCEL_BOUNDARY = 'Cancelado';

export const MESSAGE_DECLARATIONS = {
  typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
  itemDefinitions: [
    {
      id: 'pedido',
      structure: {
        type: 'object',
        properties: {
          numero: { type: 'number', title: 'Número' },
          cliente: { type: 'string', title: 'Cliente' },
        },
        required: ['numero'],
      },
    },
  ],
  errors: [],
  messages: [
    { id: 'm-order', name: ORDER_MESSAGE, itemRef: 'pedido' },
    { id: 'm-cancel', name: CANCEL_MESSAGE },
  ],
  eventDefinitions: [],
};

const NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: RECEIVE_ID,
    type: 'receive-task',
    position: { x: 0, y: 120 },
    data: { label: RECEIVE_STEP, messageRef: 'm-order', outputKey: 'pedido' },
  },
  {
    id: REGISTER_ID,
    type: 'automated-task',
    position: { x: 0, y: 260 },
    data: {
      label: REGISTER_STEP,
      activityType: 'http.request.v1',
      connectionId: ERP_CONNECTION.connectionId,
      inputMappings: [
        { id: 'input-method', key: 'method', expression: '"POST"' },
        { id: 'input-path', key: 'path', expression: '"/pedidos"' },
      ],
    },
  },
  {
    id: 'cancelled',
    type: 'exception',
    parentId: REGISTER_ID,
    position: { x: 150, y: 40 },
    data: {
      label: CANCEL_BOUNDARY,
      interrupting: true,
      eventDefinitions: [
        { id: 'd-cancel', type: 'message', messageRef: 'm-cancel' },
      ],
    },
  },
  {
    id: CHECK_ID,
    type: 'task',
    position: { x: 0, y: 400 },
    data: { label: CHECK_STEP },
  },
  endNode({ x: 40, y: 540 }),
];

/**
 * Início > "Receber o pedido" (a `pedido.recebido`, com número e cliente) > "Registrar no ERP" (com a borda "Cancelado",
 * que a `pedido.cancelado` aciona) > "Conferir o registro" > Fim. Publicado na versão 1.
 */
function messagesProcess(declarations: JsonObject): ProcessSeed {
  const document = {
    ...draftDocument({
      nodes: NODES,
      edges: [
        connect({ source: 'start', target: RECEIVE_ID }),
        connect({ source: RECEIVE_ID, target: REGISTER_ID }),
        connect({ source: REGISTER_ID, target: CHECK_ID }),
        connect({ source: 'cancelled', target: 'end' }),
        connect({ source: CHECK_ID, target: 'end' }),
      ],
    }),
    declarations,
  };
  return {
    id: MESSAGES_PROCESS_ID,
    name: 'Pedido com mensagens',
    draft: document,
    versions: [{ document }],
  };
}

export interface MessagesSeeding {
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  /** As definições da versão publicada; sem elas, só as mensagens da amostra. */
  readonly declarations?: JsonObject;
}

/** O processo publicado, a conexão da atividade dele e o vínculo no quadro da base. */
export function seedMessagesProcess({
  board,
  processes,
  declarations = MESSAGE_DECLARATIONS,
}: MessagesSeeding): void {
  processes.seed(messagesProcess(declarations));
  processes.connections.seed(ERP_CONNECTION);
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: MESSAGES_PROCESS_ID },
  });
}

export interface MessagesRunStart {
  readonly runs: ProcessRuns;
  /** A etapa em que a execução começa parada: a que recebe o pedido ou a atividade com a borda. */
  readonly at: typeof RECEIVE_ID | typeof REGISTER_ID;
  /** O prazo da espera, só na etapa que recebe o pedido. */
  readonly dueAt?: string;
}

/** Começa a execução no "Item 4", parada na etapa pedida; depois dela, a execução vai a "Conferir o registro". */
export function startMessagesRun({ runs, at, dueAt }: MessagesRunStart) {
  const wait =
    at === RECEIVE_ID
      ? ({ kind: 'message', dueAt } as const)
      : ({ kind: 'activity' } as const);
  runs.script({
    processId: MESSAGES_PROCESS_ID,
    stops: [[{ step: at, wait }], [CHECK_ID]],
  });
  return runs.startOnCard({
    cardId: 'item-4',
    bindingKey: MESSAGES_PROCESS_ID,
  });
}
