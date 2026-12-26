import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './process-documents';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type {
  ProcessSeed,
  SimulationAnswer,
  ValidationAnswer,
} from './process-service/world';

export const LINES_PROCESS_ID = 'process-lines';
export const CHECK_ID = 'check';
export const CHECK_STEP = 'Conferir pedido';
export const SPLIT_ID = 'high';
export const SPLIT = 'Valor alto?';
export const EMBEDDED_ID = 'quote';
const DATA_ID = 'invoice';
export const CALLED_ID = 'pay';
export const NOTE = 'Acima do limite, a diretoria confere.';
export const RAISED_ID = 'late';
export const NON_INTERRUPTING_ID = 'notice';
export const WAITING_JOIN_ID = 'sync';
/** As três reuniões: a exclusiva, a inclusiva e a paralela. */
export const JOIN_IDS = ['merge', 'gather', WAITING_JOIN_ID] as const;
/** A ligação que sai de "Conferir pedido", a que a validação acusa. */
export const REFUSED_FLOW_ID = 'check-out-high';
export const FLOW_PROBLEM = 'A conexão para "Valor alto?" fecha um ciclo.';

const NODES: readonly DraftNode[] = [
  startNode({ x: 240, y: 0 }),
  {
    id: CHECK_ID,
    type: 'human-task',
    position: { x: 200, y: 110 },
    data: { label: CHECK_STEP, role: 'Compras' },
  },
  {
    id: RAISED_ID,
    type: 'exception',
    parentId: CHECK_ID,
    position: { x: 150, y: 40 },
    data: {
      label: 'Pedido cancelado',
      interrupting: true,
      eventDefinitions: [{ id: 'd-late', type: 'signal' }],
    },
  },
  {
    id: NON_INTERRUPTING_ID,
    type: 'exception',
    parentId: CHECK_ID,
    position: { x: 100, y: 40 },
    data: {
      label: 'Pedido alterado',
      interrupting: false,
      eventDefinitions: [{ id: 'd-notice', type: 'signal' }],
    },
  },
  {
    id: SPLIT_ID,
    type: 'decision',
    position: { x: 200, y: 240 },
    data: {
      label: SPLIT,
      defaultBranchId: 'no',
      branches: [
        { id: 'yes', label: 'Sim', condition: 'valor acima do limite' },
        { id: 'no', label: 'Não' },
      ],
    },
  },
  {
    id: EMBEDDED_ID,
    type: 'subprocess',
    position: { x: 0, y: 390 },
    data: { label: 'Cotar', process: { nodes: [], edges: [] } },
  },
  {
    id: CALLED_ID,
    type: 'subprocess',
    position: { x: 400, y: 390 },
    data: {
      label: 'Pagar',
      called: {
        definitionId: MAIN_PROCESS_ID,
        name: EXAMPLE_PROCESS,
        version: 1,
      },
    },
  },
  {
    id: 'merge',
    type: 'merge',
    position: { x: 0, y: 520 },
    data: { label: 'Reunir as cotações' },
  },
  {
    id: 'gather',
    type: 'inclusive-join',
    position: { x: 400, y: 520 },
    data: { label: 'Reunir os pagamentos' },
  },
  {
    id: WAITING_JOIN_ID,
    type: 'parallel-join',
    position: { x: 200, y: 630 },
    data: { label: 'Juntar tudo' },
  },
  {
    id: 'note',
    type: 'annotation',
    position: { x: 520, y: 110 },
    data: { label: NOTE },
  },
  {
    id: DATA_ID,
    type: 'data-object',
    position: { x: 560, y: 250 },
    data: { label: 'Nota fiscal' },
  },
  endNode({ x: 240, y: 740 }),
];

/**
 * Um processo com cada elemento que tem regra de linha no BPMN: tarefa, subprocesso embutido, atividade de chamada,
 * decisão, as três reuniões, os dois eventos de borda, a Anotação e o Objeto de dados. Publicado na versão 1.
 */
export function linesProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: NODES,
    edges: [
      connect({ source: 'start', target: CHECK_ID }),
      connect({ source: CHECK_ID, target: SPLIT_ID }),
      connect({ source: SPLIT_ID, target: EMBEDDED_ID, sourceHandle: 'yes' }),
      connect({ source: SPLIT_ID, target: CALLED_ID, sourceHandle: 'no' }),
      connect({ source: EMBEDDED_ID, target: 'merge' }),
      connect({ source: CALLED_ID, target: 'gather' }),
      connect({ source: 'merge', target: WAITING_JOIN_ID }),
      connect({ source: 'gather', target: WAITING_JOIN_ID }),
      connect({ source: WAITING_JOIN_ID, target: 'end' }),
      connect({ source: CHECK_ID, target: DATA_ID }),
      connect({ source: DATA_ID, target: CALLED_ID }),
    ],
  });
  return {
    id: LINES_PROCESS_ID,
    name: 'Pedido com todas as linhas',
    draft: document,
    versions: [{ document }],
  };
}

/**
 * Um problema numa ligação, um erro num bloco e um aviso noutro: os três realces da validação no mesmo desenho.
 *
 * WHY: o texto do aviso não cita o nome da tarefa, que é como o teste acha o bloco no canvas.
 */
export const problemsOfEveryKind: ValidationAnswer = () => ({
  issues: [
    {
      key: `undeclared-loop:${REFUSED_FLOW_ID}`,
      code: 'undeclared-loop',
      severity: 'error',
      edgeId: REFUSED_FLOW_ID,
      message: FLOW_PROBLEM,
    },
    {
      key: `missing_output:${EMBEDDED_ID}`,
      code: 'missing_output',
      severity: 'error',
      nodeId: EMBEDDED_ID,
      message: 'Cotar não tem desenho.',
    },
    {
      key: `human_task_without_role:${CHECK_ID}`,
      code: 'human_task_without_role',
      severity: 'warning',
      nodeId: CHECK_ID,
      message: 'A tarefa não tem papel responsável.',
    },
  ],
  levels: [],
});

/** A simulação parada com as quatro marcas do diagrama: etapa atual, em espera, concluída e borda acionada. */
export const everyMarkSimulation: SimulationAnswer = () => ({
  status: 'running',
  finished: false,
  outcome: null,
  applied: 1,
  trail: [{ type: 'process-started' }],
  open: [],
  states: {
    start: 'done',
    [CHECK_ID]: 'done',
    [EMBEDDED_ID]: 'active',
    [WAITING_JOIN_ID]: 'waiting',
  },
  takenExits: ['start:out', `${CHECK_ID}:${RAISED_ID}`],
  data: {},
  issues: [],
});
