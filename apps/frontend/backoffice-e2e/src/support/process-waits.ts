import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const WAITS_PROCESS_ID = 'process-waits';
export const WAITS_PROCESS = 'Envio com esperas';
export const PREPARE_STEP = 'Preparar o envio';
export const TIMER_STEP = 'Aguardar a janela do fornecedor';
export const EVENT_STEP = 'Aguardar a confirmação do pagamento';
export const SHIP_STEP = 'Enviar o pedido';
/** O evento que o bloco de espera aguarda; o sinal do painel leva este nome. */
export const PAYMENT_EVENT = 'pagamento-confirmado';

export const PREPARE_ID = 'prepare';
export const TIMER_ID = 'cool-off';
export const EVENT_ID = 'payment';
export const SHIP_ID = 'ship';

const NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: PREPARE_ID,
    type: 'task',
    position: { x: 0, y: 120 },
    data: { label: PREPARE_STEP },
  },
  {
    id: TIMER_ID,
    type: 'timer',
    position: { x: 0, y: 240 },
    data: {
      label: TIMER_STEP,
      timerMode: 'duration',
      duration: { amount: 2, unit: 'days' },
    },
  },
  {
    id: EVENT_ID,
    type: 'wait-event',
    position: { x: 0, y: 360 },
    data: { label: EVENT_STEP, eventName: PAYMENT_EVENT },
  },
  {
    id: SHIP_ID,
    type: 'task',
    position: { x: 0, y: 480 },
    data: { label: SHIP_STEP },
  },
  endNode({ x: 40, y: 640 }),
];

/** Início > Preparar > temporizador de 2 dias > espera pelo evento `pagamento-confirmado` > Enviar > Fim. */
export function waitsProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: NODES,
    edges: [
      connect({ source: 'start', target: PREPARE_ID }),
      connect({ source: PREPARE_ID, target: TIMER_ID }),
      connect({ source: TIMER_ID, target: EVENT_ID }),
      connect({ source: EVENT_ID, target: SHIP_ID, sourceHandle: 'received' }),
      connect({ source: SHIP_ID, target: 'end' }),
    ],
  });
  return {
    id: WAITS_PROCESS_ID,
    name: WAITS_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}
