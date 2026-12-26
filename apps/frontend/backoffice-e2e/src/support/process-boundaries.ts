/** A amostra dos specs dos eventos de borda: uma atividade com as bordas que cada teste pede e a etapa de cada uma. */
import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import { ERP_CONNECTION } from './connection-seeds';
import type { ProcessRuns } from './execution/process-runs';
import type { JsonObject } from './execution/records';
import type { ScriptStop } from './execution/run-scripts';
import {
  connect,
  type DraftEdge,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed, ProcessWorld } from './process-service/world';

export const BOUNDARIES_PROCESS_ID = 'process-boundaries';
/** O card da base em que os specs começam a execução. */
export const BOUNDARIES_CARD = 'Item 4';
export const BOUNDARIES_CARD_ID = 'item-4';
/** A etapa que vem depois da atividade, no caminho normal. */
export const CLOSE_ID = 'close';
export const CLOSE_STEP = 'Fechar o pedido';
export const CANCEL_MESSAGE = 'pedido.cancelado';
export const COMMENT_MESSAGE = 'pedido.comentado';
export const HALT_SIGNAL = 'parada-geral';
/** O código com que o worker desiste quando a API responde com um erro do cliente. */
export const STOCK_CODE = 'http_client_error';

export const BOUNDARY_DECLARATIONS = {
  typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
  itemDefinitions: [],
  errors: [{ id: 'e-stock', name: 'Sem estoque', errorCode: STOCK_CODE }],
  escalations: [{ id: 'x-legal', name: 'Jurídico', escalationCode: 'JUR' }],
  signals: [{ id: 's-halt', name: HALT_SIGNAL }],
  messages: [
    { id: 'm-cancel', name: CANCEL_MESSAGE },
    { id: 'm-comment', name: COMMENT_MESSAGE },
  ],
  eventDefinitions: [],
};

/** O bloco da atividade, que a amostra põe no lugar dele no desenho. */
export interface ActivityBlock {
  readonly id: string;
  readonly type: string;
  readonly data: JsonObject;
}

export const REVIEW_STEP = 'Analisar o pedido';
/** A atividade que uma pessoa faz. */
export const REVIEW: ActivityBlock = {
  id: 'review',
  type: 'human-task',
  data: { label: REVIEW_STEP },
};

export const RESERVE_STEP = 'Reservar o estoque';
/** A atividade que o worker faz. */
export const RESERVE: ActivityBlock = {
  id: 'reserve',
  type: 'automated-task',
  data: {
    label: RESERVE_STEP,
    activityType: 'http.request.v1',
    connectionId: ERP_CONNECTION.connectionId,
    inputMappings: [
      { id: 'input-method', key: 'method', expression: '"POST"' },
      { id: 'input-path', key: 'path', expression: '"/reservas"' },
    ],
  },
};

export const CHECK_ITEMS_STEP = 'Conferir os volumes';
/** A atividade que abre uma tarefa por volume, duas de cada vez. */
export const CHECK_ITEMS: ActivityBlock = {
  id: 'check-items',
  type: 'for-each',
  data: {
    label: CHECK_ITEMS_STEP,
    source: 'etapas.volumes.lista',
    maxConcurrency: 2,
  },
};

export const PAYMENT_BLOCK = 'Pagamento';
/** O bloco com uma etapa dentro. */
export const PAYMENT: ActivityBlock = {
  id: 'payment',
  type: 'subprocess',
  data: {
    label: PAYMENT_BLOCK,
    process: {
      nodes: [
        startNode({ x: 40, y: 0 }),
        {
          id: 'pay',
          type: 'human-task',
          position: { x: 0, y: 120 },
          data: { label: 'Pagar o fornecedor' },
        },
        endNode({ x: 40, y: 280 }),
      ],
      edges: [
        connect({ source: 'start', target: 'pay' }),
        connect({ source: 'pay', target: 'end' }),
      ],
    },
  },
};
/** O endereço da etapa de dentro do "Pagamento". */
export const PAY_REF = 'payment/pay';

/** Uma borda da atividade e a etapa a que ela leva. */
export interface BoundarySample {
  readonly id: string;
  readonly name: string;
  readonly interrupting: boolean;
  /** O gatilho; sem ele, a borda captura qualquer erro. */
  readonly definition?: JsonObject;
  /** O nome da etapa do caminho dela. */
  readonly leadsTo: string;
}

/** O endereço da etapa do caminho da borda, para o roteiro da execução. */
export function pathOf({ id }: BoundarySample): string {
  return `${id}-path`;
}

const BOUNDARY_Y = 48;
const FIRST_BOUNDARY_X = 140;
const BOUNDARY_STEP = 40;
const PATH_X = 320;
const FIRST_PATH_Y = 120;
const PATH_STEP = 120;

interface PlacedBoundary {
  readonly boundary: BoundarySample;
  readonly ownerId: string;
  readonly index: number;
}

/** A borda na linha de baixo da atividade, da direita para a esquerda, e a etapa dela ao lado. */
function boundaryNodes({
  boundary,
  ownerId,
  index,
}: PlacedBoundary): readonly DraftNode[] {
  const { id, name, interrupting, definition, leadsTo } = boundary;
  return [
    {
      id,
      type: 'exception',
      parentId: ownerId,
      position: { x: FIRST_BOUNDARY_X - index * BOUNDARY_STEP, y: BOUNDARY_Y },
      data: {
        label: name,
        interrupting,
        ...(definition === undefined
          ? {}
          : { eventDefinitions: [{ id: `d-${id}`, ...definition }] }),
      },
    },
    {
      id: pathOf(boundary),
      type: 'human-task',
      position: { x: PATH_X, y: FIRST_PATH_Y + index * PATH_STEP },
      data: { label: leadsTo },
    },
  ];
}

function boundaryEdges(boundary: BoundarySample): readonly DraftEdge[] {
  const target = pathOf(boundary);
  return [
    connect({ source: boundary.id, target }),
    connect({ source: target, target: 'end' }),
  ];
}

export interface BoundariesProcess {
  readonly activity: ActivityBlock;
  readonly boundaries: readonly BoundarySample[];
  /** As definições do processo; sem elas, as da amostra. */
  readonly declarations?: JsonObject;
}

/**
 * Início > a atividade, com as bordas presas a ela e uma etapa no caminho de cada uma > "Fechar o pedido" > Fim.
 * Publicado na versão 1.
 */
function boundariesProcess({
  activity,
  boundaries,
  declarations = BOUNDARY_DECLARATIONS,
}: BoundariesProcess): ProcessSeed {
  const document = {
    ...draftDocument({
      nodes: [
        startNode({ x: 40, y: 0 }),
        { ...activity, position: { x: 0, y: 120 } },
        ...boundaries.flatMap((boundary, index) =>
          boundaryNodes({ boundary, ownerId: activity.id, index }),
        ),
        {
          id: CLOSE_ID,
          type: 'human-task',
          position: { x: 0, y: 320 },
          data: { label: CLOSE_STEP },
        },
        endNode({ x: 40, y: 480 }),
      ],
      edges: [
        connect({ source: 'start', target: activity.id }),
        connect({ source: activity.id, target: CLOSE_ID }),
        ...boundaries.flatMap(boundaryEdges),
        connect({ source: CLOSE_ID, target: 'end' }),
      ],
    }),
    declarations,
  };
  return {
    id: BOUNDARIES_PROCESS_ID,
    name: 'Pedido com bordas',
    draft: document,
    versions: [{ document }],
  };
}

export interface BoundariesFixtures {
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  readonly runs: ProcessRuns;
}

export interface BoundariesRunStart extends BoundariesProcess {
  /** As paradas da execução, a partir da atividade. */
  readonly stops: readonly ScriptStop[];
}

/** Publica o processo com a atividade e as bordas pedidas e começa a execução no "Item 4", parada na primeira parada. */
export function startBoundariesRun(
  { board, processes, runs }: BoundariesFixtures,
  { stops, ...drawing }: BoundariesRunStart,
): string {
  processes.seed(boundariesProcess(drawing));
  processes.connections.seed(ERP_CONNECTION);
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: BOUNDARIES_PROCESS_ID },
  });
  runs.script({ processId: BOUNDARIES_PROCESS_ID, stops });
  return runs.startOnCard({
    cardId: BOUNDARIES_CARD_ID,
    bindingKey: BOUNDARIES_PROCESS_ID,
  });
}
