import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './process-documents';
import {
  connect,
  type DraftEdge,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import { readJsonFile } from './process-service/files';
import type { ProcessSeed, ValidationAnswer } from './process-service/world';

export const SHAPES_PROCESS_ID = 'process-shapes';

/** O id do bloco de cada tipo no desenho; o Início e o Fim são `start` e `end`. */
export const WAIT_ID = 'wait';
export const THROW_ID = 'throw';
export const TIMER_ID = 'timer';
export const STEP_ID = 'step';
export const HUMAN_ID = 'human';
export const HUMAN_STEP = 'Conferir pedido';
export const APPROVAL_ID = 'approval';
export const AUTOMATED_ID = 'automated';
export const SCRIPT_ID = 'script';
export const SEND_ID = 'send';
export const RECEIVE_ID = 'receive';
export const FOR_EACH_ID = 'each';
export const EMBEDDED_ID = 'embedded';
export const CALLED_ID = 'called';
export const DECISION_ID = 'decision';
export const DECISION = 'Valor alto?';
export const INTERRUPTING_ID = 'late';
export const NON_INTERRUPTING_ID = 'reminder';

/** Os desvios, com o sinal que cada um leva dentro do losango; a Decisão por evento leva um desenho, sem texto. */
export const GATEWAY_SIGNS = {
  [DECISION_ID]: '×',
  merge: '×',
  'inclusive-split': '○',
  'inclusive-join': '○',
  'parallel-split': '+',
  'parallel-join': '+',
  loop: '↻',
  'event-gateway': '',
} as const;

export const GATEWAY_IDS = Object.keys(GATEWAY_SIGNS);

export const EVENT_IDS = [
  'start',
  WAIT_ID,
  THROW_ID,
  TIMER_ID,
  INTERRUPTING_ID,
  NON_INTERRUPTING_ID,
  'end',
] as const;

/** Os eventos presos à borda de uma etapa. */
export const EXCEPTION_IDS: ReadonlySet<string> = new Set([
  INTERRUPTING_ID,
  NON_INTERRUPTING_ID,
]);

export const ACTIVITY_IDS = [
  STEP_ID,
  HUMAN_ID,
  APPROVAL_ID,
  AUTOMATED_ID,
  SCRIPT_ID,
  SEND_ID,
  RECEIVE_ID,
  FOR_EACH_ID,
  EMBEDDED_ID,
  CALLED_ID,
] as const;

const COLUMN = 288;
const ROW = 176;

interface Cell {
  readonly column: number;
  readonly row: number;
}

/** A posição na grade da amostra, com espaço para o nome ao lado de cada forma. */
function at({ column, row }: Cell): DraftNode['position'] {
  return { x: column * COLUMN, y: row * ROW };
}

const BRANCHES = [
  { id: 'yes', label: 'Sim' },
  { id: 'no', label: 'Não' },
];

const EVENTS: readonly DraftNode[] = [
  startNode(at({ column: 0, row: 0 })),
  {
    id: WAIT_ID,
    type: 'wait-event',
    position: at({ column: 1, row: 0 }),
    data: {
      label: 'Aguardar o pagamento',
      deadline: { amount: 48, unit: 'hours' },
    },
  },
  {
    id: THROW_ID,
    type: 'throw-event',
    position: at({ column: 2, row: 0 }),
    data: { label: 'Avisar o atraso' },
  },
  {
    id: TIMER_ID,
    type: 'timer',
    position: at({ column: 3, row: 0 }),
    data: { label: 'Esperar o prazo', duration: { amount: 2, unit: 'days' } },
  },
  endNode(at({ column: 4, row: 0 })),
];

const ACTIVITIES: readonly DraftNode[] = [
  {
    id: STEP_ID,
    type: 'task',
    position: at({ column: 0, row: 1 }),
    data: { label: 'Separar o material' },
  },
  {
    id: HUMAN_ID,
    type: 'human-task',
    position: at({ column: 1, row: 1 }),
    data: { label: HUMAN_STEP, role: 'Compras' },
  },
  {
    id: INTERRUPTING_ID,
    type: 'exception',
    parentId: HUMAN_ID,
    position: { x: 136, y: 48 },
    data: {
      label: 'Atrasou',
      interrupting: true,
      eventDefinitions: [{ id: 'd-late', type: 'timer', timeDuration: 'P3D' }],
    },
  },
  {
    id: NON_INTERRUPTING_ID,
    type: 'exception',
    parentId: HUMAN_ID,
    position: { x: 80, y: 48 },
    data: {
      label: 'Lembrar',
      interrupting: false,
      eventDefinitions: [
        { id: 'd-reminder', type: 'timer', timeDuration: 'P1D' },
      ],
    },
  },
  {
    id: APPROVAL_ID,
    type: 'approval',
    position: at({ column: 2, row: 1 }),
    data: { label: 'Aprovar a compra', role: 'Diretoria' },
  },
  {
    id: AUTOMATED_ID,
    type: 'automated-task',
    position: at({ column: 3, row: 1 }),
    data: { label: 'Registrar no ERP' },
  },
  {
    id: SCRIPT_ID,
    type: 'script-task',
    position: at({ column: 5, row: 2 }),
    data: { label: 'Calcular o total' },
  },
  {
    id: SEND_ID,
    type: 'send-message',
    position: at({ column: 4, row: 1 }),
    data: { label: 'Mandar o recibo' },
  },
  {
    id: RECEIVE_ID,
    type: 'receive-task',
    position: at({ column: 5, row: 1 }),
    data: { label: 'Receber a nota' },
  },
  {
    id: FOR_EACH_ID,
    type: 'for-each',
    position: at({ column: 0, row: 2 }),
    data: { label: 'Contar os itens', maxConcurrency: 3 },
  },
  {
    id: EMBEDDED_ID,
    type: 'subprocess',
    position: at({ column: 1, row: 2 }),
    data: { label: 'Cotar', process: { nodes: [], edges: [] } },
  },
  {
    id: CALLED_ID,
    type: 'subprocess',
    position: at({ column: 2, row: 2 }),
    data: {
      label: 'Pagar',
      called: {
        definitionId: MAIN_PROCESS_ID,
        name: EXAMPLE_PROCESS,
        version: 1,
      },
    },
  },
];

const GATEWAYS: readonly DraftNode[] = [
  {
    id: DECISION_ID,
    type: 'decision',
    position: at({ column: 3, row: 2 }),
    data: { label: DECISION, branches: BRANCHES },
  },
  {
    id: 'merge',
    type: 'merge',
    position: at({ column: 4, row: 2 }),
    data: { label: 'Reunir as cotações' },
  },
  {
    id: 'inclusive-split',
    type: 'inclusive-split',
    position: at({ column: 0, row: 3 }),
    data: { label: 'Quais setores?', branches: BRANCHES },
  },
  {
    id: 'inclusive-join',
    type: 'inclusive-join',
    position: at({ column: 1, row: 3 }),
    data: { label: 'Reunir os setores' },
  },
  {
    id: 'parallel-split',
    type: 'parallel-split',
    position: at({ column: 2, row: 3 }),
    data: { label: 'Dividir', branches: BRANCHES },
  },
  {
    id: 'parallel-join',
    type: 'parallel-join',
    position: at({ column: 3, row: 3 }),
    data: { label: 'Juntar tudo' },
  },
  {
    id: 'loop',
    type: 'loop',
    position: at({ column: 4, row: 3 }),
    data: { label: 'Repetir a conta', maxPasses: 3 },
  },
  {
    id: 'event-gateway',
    type: 'event-gateway',
    position: at({ column: 5, row: 3 }),
    data: { label: 'O que chega primeiro?' },
  },
];

/** A única ligação que sai de um ramo; o "Não" da decisão fica solto. */
const YES_FLOW: DraftEdge = connect({
  source: DECISION_ID,
  target: 'merge',
  sourceHandle: 'yes',
});

export const SHAPE_NODES: readonly DraftNode[] = [
  ...EVENTS,
  ...ACTIVITIES,
  ...GATEWAYS,
];

/** Os que só documentam o processo e ficam fora do fluxo. */
const OUT_OF_FLOW: readonly string[] = ['annotation', 'data-object'];

/** Os tipos de nó do catálogo do serviço, menos a Anotação e o Objeto de dados, que ficam fora do fluxo. */
export function flowKindsOfCatalog(): string[] {
  const { items } = readJsonFile('node-types.json') as {
    readonly items: readonly { readonly kind: string }[];
  };
  return items
    .map(({ kind }) => kind)
    .filter((kind) => !OUT_OF_FLOW.includes(kind));
}

/** Um processo com um bloco de cada tipo do catálogo, em grade, publicado na versão 1. */
export function shapesProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: SHAPE_NODES,
    edges: [
      connect({ source: 'start', target: HUMAN_ID }),
      connect({ source: HUMAN_ID, target: DECISION_ID }),
      YES_FLOW,
    ],
  });
  return {
    id: SHAPES_PROCESS_ID,
    name: 'Um bloco de cada tipo',
    draft: document,
    versions: [{ document }],
  };
}

/** Um erro no desvio, no evento e na atividade: o mesmo realce nas três figuras. */
export const everyFigureWithError: ValidationAnswer = () => ({
  issues: [DECISION_ID, 'end', STEP_ID].map((nodeId) => ({
    key: `missing_input:${nodeId}`,
    code: 'missing_input',
    severity: 'error' as const,
    nodeId,
    message: 'O bloco não tem conexão de entrada.',
  })),
  levels: [],
});
