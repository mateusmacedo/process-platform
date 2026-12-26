/**
 * A amostra dos specs dos eventos do fluxo e dos fins: "Pedido com término", que avisa o quadro da separação, espera dois
 * dias, espera o pagamento e só então confere, cobra e analisa o crédito ao mesmo tempo; o crédito negado encerra tudo.
 */
import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import { ERP_CONNECTION } from './connection-seeds';
import type { ProcessRuns } from './execution/process-runs';
import type { ScriptStop } from './execution/run-scripts';
import {
  connect,
  type DraftNode,
  draftDocument,
  startNode,
} from './process-drafts';
import type { ProcessSeed, ProcessWorld } from './process-service/world';

export const FLOW_EVENTS_PROCESS_ID = 'process-flow-events';
export const FLOW_EVENTS_CARD_ID = 'item-4';
export const FLOW_EVENTS_CARD = 'Item 4';

const MILESTONE_ID = 'separation';
export const MILESTONE = 'Separação';
export const TIMER_ID = 'window';
export const TIMER_STEP = 'Esperar a janela de entrega';
const PAYMENT_ID = 'payment';
export const PAYMENT_STEP = 'Esperar o pagamento';
export const PAYMENT_MESSAGE = 'pagamento.confirmado';
export const CHECK_ID = 'check';
export const CHECK_STEP = 'Conferir os volumes';
export const CHARGE_ID = 'charge';
export const CHARGE_STEP = 'Cobrar no ERP';
export const CREDIT_ID = 'credit';
export const CREDIT_STEP = 'Analisar o crédito';
/** O Fim com término: o crédito negado encerra a conferência e a cobrança. */
export const REFUSED_END = { step: 'refused', name: 'Pedido recusado' };

export const PAYMENT_DECLARATIONS = {
  typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
  itemDefinitions: [],
  errors: [],
  messages: [{ id: 'm-payment', name: PAYMENT_MESSAGE }],
  eventDefinitions: [],
};

const NODES: readonly DraftNode[] = [
  startNode({ x: 340, y: 0 }),
  {
    id: MILESTONE_ID,
    type: 'throw-event',
    position: { x: 300, y: 120 },
    data: { label: 'Avisar a separação', milestone: MILESTONE },
  },
  {
    id: TIMER_ID,
    type: 'timer',
    position: { x: 300, y: 240 },
    data: {
      label: TIMER_STEP,
      eventDefinitions: [
        { id: 'd-window', type: 'timer', timeDuration: 'P2D' },
      ],
    },
  },
  {
    id: PAYMENT_ID,
    type: 'wait-event',
    position: { x: 300, y: 360 },
    data: {
      label: PAYMENT_STEP,
      eventDefinitions: [
        { id: 'd-payment', type: 'message', messageRef: 'm-payment' },
      ],
    },
  },
  {
    id: 'split',
    type: 'parallel-split',
    position: { x: 300, y: 480 },
    data: {
      label: 'Em paralelo',
      branches: [
        { id: 'checking', label: 'Conferência' },
        { id: 'charging', label: 'Cobrança' },
        { id: 'analysing', label: 'Crédito' },
      ],
    },
  },
  {
    id: CHECK_ID,
    type: 'task',
    position: { x: 0, y: 640 },
    data: { label: CHECK_STEP },
  },
  {
    id: CHARGE_ID,
    type: 'automated-task',
    position: { x: 300, y: 640 },
    data: {
      label: CHARGE_STEP,
      activityType: 'http.request.v1',
      connectionId: ERP_CONNECTION.connectionId,
      inputMappings: [
        { id: 'input-method', key: 'method', expression: '"POST"' },
        { id: 'input-path', key: 'path', expression: '"/cobrancas"' },
      ],
    },
  },
  {
    id: CREDIT_ID,
    type: 'task',
    position: { x: 600, y: 640 },
    data: { label: CREDIT_STEP },
  },
  {
    id: 'checked',
    type: 'end',
    position: { x: 40, y: 800 },
    data: { label: 'Volumes conferidos', outcome: 'completed' },
  },
  {
    id: 'charged',
    type: 'end',
    position: { x: 340, y: 800 },
    data: { label: 'Pedido cobrado', outcome: 'completed' },
  },
  {
    id: REFUSED_END.step,
    type: 'end',
    position: { x: 640, y: 800 },
    data: {
      label: REFUSED_END.name,
      outcome: 'rejected',
      eventDefinitions: [{ id: 'd-terminate', type: 'terminate' }],
    },
  },
];

function flowEventsProcess(): ProcessSeed {
  const document = {
    ...draftDocument({
      nodes: NODES,
      edges: [
        connect({ source: 'start', target: MILESTONE_ID }),
        connect({ source: MILESTONE_ID, target: TIMER_ID }),
        connect({ source: TIMER_ID, target: PAYMENT_ID }),
        connect({
          source: PAYMENT_ID,
          target: 'split',
          sourceHandle: 'received',
        }),
        connect({
          source: 'split',
          target: CHECK_ID,
          sourceHandle: 'checking',
        }),
        connect({
          source: 'split',
          target: CHARGE_ID,
          sourceHandle: 'charging',
        }),
        connect({
          source: 'split',
          target: CREDIT_ID,
          sourceHandle: 'analysing',
        }),
        connect({ source: CHECK_ID, target: 'checked' }),
        connect({ source: CHARGE_ID, target: 'charged' }),
        connect({ source: CREDIT_ID, target: REFUSED_END.step }),
      ],
    }),
    declarations: PAYMENT_DECLARATIONS,
  };
  return {
    id: FLOW_EVENTS_PROCESS_ID,
    name: 'Pedido com término',
    draft: document,
    versions: [{ document }],
  };
}

export interface FlowEventsWorlds {
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
}

/** Publica o processo, com a conexão da cobrança e o vínculo que leva o marco à coluna "Concluído". */
export function seedFlowEvents({ board, processes }: FlowEventsWorlds): void {
  processes.connections.seed(ERP_CONNECTION);
  processes.seed(flowEventsProcess());
  seedBinding({
    board,
    binding: {
      triggerColumnId: 'doing',
      processId: FLOW_EVENTS_PROCESS_ID,
      milestones: [{ milestone: MILESTONE, columnId: 'done' }],
    },
  });
}

/** A conferência, a cobrança e a análise do crédito, abertas ao mesmo tempo. */
const OPEN_PATHS: ScriptStop = [
  CHECK_ID,
  { step: CHARGE_ID, wait: { kind: 'activity' } },
  CREDIT_ID,
];

/** Começa a execução já com os três caminhos abertos, depois do pagamento. */
export function startOpenPaths(runs: ProcessRuns): string {
  runs.script({ processId: FLOW_EVENTS_PROCESS_ID, stops: [OPEN_PATHS] });
  return runs.startOnCard({
    cardId: FLOW_EVENTS_CARD_ID,
    bindingKey: FLOW_EVENTS_PROCESS_ID,
  });
}
