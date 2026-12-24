/** A amostra dos specs da escuta de sinais: uma tarefa com duas bordas de sinal e uma espera por dois sinais. */
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const LISTENING_PROCESS_ID = 'process-listening';
export const LISTENING_PROCESS = 'Pedido com sinais';
export const SEPARATE_ID = 'separate';
export const SEPARATE_STEP = 'Separar o pedido';
export const LISTEN_ID = 'listen';
export const LISTEN_STEP = 'Aguardar o pagamento';
export const CLOSE_ID = 'close';
export const CLOSE_STEP = 'Fechar o pedido';
export const PAID_SIGNAL = 'pedido-pago';
export const STOP_SIGNAL = 'parada-geral';
/** A borda que interrompe a separação com a `parada-geral`. */
export const STOP_BOUNDARY = 'Parada';
/** A borda que abre outro caminho com qualquer sinal, sem interromper a separação. */
export const NOTICE_BOUNDARY = 'Aviso';

const DECLARATIONS = {
  typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
  itemDefinitions: [],
  errors: [],
  signals: [
    { id: 's-paid', name: PAID_SIGNAL },
    { id: 's-stop', name: STOP_SIGNAL },
  ],
  eventDefinitions: [],
};

const NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: SEPARATE_ID,
    type: 'task',
    position: { x: 0, y: 120 },
    data: { label: SEPARATE_STEP },
  },
  {
    id: 'stop',
    type: 'exception',
    parentId: SEPARATE_ID,
    position: { x: 150, y: 40 },
    data: {
      label: STOP_BOUNDARY,
      interrupting: true,
      eventDefinitions: [{ id: 'd-stop', type: 'signal', signalRef: 's-stop' }],
    },
  },
  {
    id: 'notice',
    type: 'exception',
    parentId: SEPARATE_ID,
    position: { x: 100, y: 40 },
    data: {
      label: NOTICE_BOUNDARY,
      interrupting: false,
      eventDefinitions: [{ id: 'd-notice', type: 'signal' }],
    },
  },
  {
    id: LISTEN_ID,
    type: 'wait-event',
    position: { x: 0, y: 260 },
    data: {
      label: LISTEN_STEP,
      eventDefinitions: [
        { id: 'd-paid', type: 'signal', signalRef: 's-paid' },
        { id: 'd-halt', type: 'signal', signalRef: 's-stop' },
      ],
    },
  },
  {
    id: CLOSE_ID,
    type: 'task',
    position: { x: 0, y: 380 },
    data: { label: CLOSE_STEP },
  },
  endNode({ x: 40, y: 520 }),
];

/**
 * Início > "Separar o pedido" (com as bordas "Parada" e "Aviso") > "Aguardar o pagamento" (os sinais `pedido-pago` e
 * `parada-geral`) > "Fechar o pedido", que não escuta nada > Fim. Publicado na versão 1.
 */
export function listeningProcess(): ProcessSeed {
  const document = {
    ...draftDocument({
      nodes: NODES,
      edges: [
        connect({ source: 'start', target: SEPARATE_ID }),
        connect({ source: SEPARATE_ID, target: LISTEN_ID }),
        connect({ source: 'stop', target: 'end' }),
        connect({ source: 'notice', target: 'end' }),
        connect({
          source: LISTEN_ID,
          target: CLOSE_ID,
          sourceHandle: 'received',
        }),
        connect({ source: CLOSE_ID, target: 'end' }),
      ],
    }),
    declarations: DECLARATIONS,
  };
  return {
    id: LISTENING_PROCESS_ID,
    name: LISTENING_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}
