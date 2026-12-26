/** As amostras do vínculo por evento: o processo da base com Inícios que começam sozinhos e com dois sem gatilho. */
import type { EventStartRecord } from './board-service/records';
import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './process-documents';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { JsonObject } from './process-service/records';
import type { ProcessSeed } from './process-service/world';

const FIRST_STEP_ID = 'task-1';
const MERGE_ID = 'merge';

/** O Início por tempo da amostra: todo dia às oito, a partir de uma data distante. */
export const ROUTINE_START = 'Todo dia';
/** O Início por mensagem da amostra. */
export const ORDER_START = 'Pedido chegou';
export const ORDER_MESSAGE = 'pedido.recebido';
/** Os dois Inícios sem gatilho da outra amostra. */
export const SHOP_START = 'Loja';
export const SITE_START = 'Site';

/** O que o `board` guarda dos Inícios por evento da amostra no vínculo. */
export const EVENT_STARTS: readonly EventStartRecord[] = [
  { nodeId: 'routine', name: ROUTINE_START, kind: 'timer' },
  {
    nodeId: 'order',
    name: ORDER_START,
    kind: 'message',
    eventName: ORDER_MESSAGE,
  },
];

const DECLARATIONS = {
  typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
  itemDefinitions: [],
  errors: [],
  messages: [{ id: 'm-order', name: ORDER_MESSAGE }],
  eventDefinitions: [],
};

/** Os dois Inícios > a convergência > "Primeira etapa" > Fim. */
function documentWith(starts: readonly DraftNode[]): JsonObject {
  return {
    ...draftDocument({
      nodes: [
        ...starts,
        {
          id: MERGE_ID,
          type: 'merge',
          position: { x: 170, y: 140 },
          data: { label: 'Qualquer começo' },
        },
        {
          id: FIRST_STEP_ID,
          type: 'task',
          position: { x: 130, y: 280 },
          data: { label: 'Primeira etapa' },
        },
        endNode({ x: 170, y: 420 }),
      ],
      edges: [
        ...starts.map(({ id }) => connect({ source: id, target: MERGE_ID })),
        connect({ source: MERGE_ID, target: FIRST_STEP_ID }),
        connect({ source: FIRST_STEP_ID, target: 'end' }),
      ],
    }),
    declarations: DECLARATIONS,
  };
}

const EVENT_DOCUMENT = documentWith([
  {
    id: 'routine',
    type: 'start',
    position: { x: 0, y: 0 },
    data: {
      label: ROUTINE_START,
      eventDefinitions: [
        {
          id: 'd-routine',
          type: 'timer',
          timeCycle: 'R/2099-01-05T08:00/P1D',
          timeZone: 'America/Sao_Paulo',
        },
      ],
    },
  },
  {
    id: 'order',
    type: 'start',
    position: { x: 340, y: 0 },
    data: {
      label: ORDER_START,
      eventDefinitions: [
        { id: 'd-order', type: 'message', messageRef: 'm-order' },
      ],
    },
  },
]);

const PLAIN_DOCUMENT = documentWith([
  { ...startNode({ x: 0, y: 0 }), id: 'shop', data: { label: SHOP_START } },
  { ...startNode({ x: 340, y: 0 }), id: 'site', data: { label: SITE_START } },
]);

export interface EventStartsVersion {
  /** `false` tira a versão de novos inícios. */
  readonly active: boolean;
}

/** O processo da base, publicado na versão 1 com um Início por tempo e um por mensagem, e nenhum sem gatilho. */
export function processWithEventStarts({
  active,
}: EventStartsVersion): ProcessSeed {
  return {
    id: MAIN_PROCESS_ID,
    name: EXAMPLE_PROCESS,
    draft: EVENT_DOCUMENT,
    versions: [{ document: EVENT_DOCUMENT, active }],
  };
}

/** O processo da base, publicado na versão 1 com dois Inícios sem gatilho. */
export function processWithPlainStarts(): ProcessSeed {
  return {
    id: MAIN_PROCESS_ID,
    name: EXAMPLE_PROCESS,
    draft: PLAIN_DOCUMENT,
    versions: [{ document: PLAIN_DOCUMENT }],
  };
}
