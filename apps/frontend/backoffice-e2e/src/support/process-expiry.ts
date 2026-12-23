import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const EXPIRY_PROCESS_ID = 'process-expiry';
export const EXPIRY_PROCESS = 'Pedido com prazo';
export const REVIEW_STEP = 'Revisar o pedido';
export const APPROVE_STEP = 'Aprovar o pedido';
export const CONCLUDE_STEP = 'Concluir o pedido';
export const REVIEW_ID = 'review';
export const APPROVE_ID = 'approve';
export const CONCLUDE_ID = 'conclude';
export const REFUND_STEP = 'Registrar o estorno';
export const REFUND_ID = 'refund';
/** O campo obrigatório de "Registrar o estorno": o `confirm` da intervenção o preenche. */
export const PROTOCOL_LABEL = 'Protocolo';
/** O campo que decide se "Protocolo" aparece, no formulário condicional do estorno. */
export const REFUND_KIND_LABEL = 'Tipo de estorno';
export const REFUND_IN_CASH = 'Dinheiro';
export const REFUND_ON_CARD = 'Cartão';

const ONE_DAY = { amount: 1, unit: 'days' } as const;

const PROTOCOL_FIELD = {
  id: 'protocol',
  label: PROTOCOL_LABEL,
  type: 'text',
  required: true,
} as const;

const PLAIN_REFUND_FIELDS: readonly object[] = [PROTOCOL_FIELD];

/** O estorno que só pede o protocolo quando é no cartão. */
export const CONDITIONAL_REFUND_FIELDS: readonly object[] = [
  {
    id: 'kind',
    label: REFUND_KIND_LABEL,
    type: 'choice',
    required: true,
    options: [REFUND_IN_CASH, REFUND_ON_CARD],
    key: 'tipo',
  },
  {
    ...PROTOCOL_FIELD,
    visibleWhen: `formulario.tipo == "${REFUND_ON_CARD}"`,
  },
];

/** O campo obrigatório que o `confirm` da intervenção não recebe. */
export const RECEIPT_LABEL = 'Comprovante';

/** O estorno que pede o comprovante em arquivo. */
export const RECEIPT_REFUND_FIELDS: readonly object[] = [
  PROTOCOL_FIELD,
  {
    id: 'receipt',
    label: RECEIPT_LABEL,
    type: 'file',
    required: true,
    file: { types: ['pdf'], maxBytes: 512000 },
  },
];

const nodesWith = (refundFields: readonly object[]): readonly DraftNode[] => [
  startNode({ x: 40, y: 0 }),
  {
    id: REVIEW_ID,
    type: 'human-task',
    position: { x: 0, y: 120 },
    data: { label: REVIEW_STEP, dueIn: ONE_DAY, onExpiry: 'open-incident' },
  },
  {
    id: APPROVE_ID,
    type: 'approval',
    position: { x: 0, y: 240 },
    data: { label: APPROVE_STEP, dueIn: ONE_DAY, onExpiry: 'open-incident' },
  },
  {
    id: CONCLUDE_ID,
    type: 'task',
    position: { x: 0, y: 360 },
    data: { label: CONCLUDE_STEP },
  },
  {
    id: REFUND_ID,
    type: 'human-task',
    position: { x: 0, y: 480 },
    data: {
      label: REFUND_STEP,
      dueIn: ONE_DAY,
      onExpiry: 'open-incident',
      fields: refundFields,
    },
  },
  endNode({ x: 40, y: 640 }),
];

/**
 * Início > "Revisar o pedido" (tarefa humana) > "Aprovar o pedido" (aprovação) > "Concluir o pedido" > "Registrar o
 * estorno" (tarefa humana com o campo obrigatório "Protocolo") > Fim, com o prazo de um dia e `onExpiry` `open-incident`
 * nas etapas de pessoa: o vencimento abre uma intervenção em vez de seguir pelo caminho "Prazo expirado". Publicado na
 * versão 1. `refundFields` troca os campos do estorno.
 */
export function expiryProcess(
  refundFields: readonly object[] = PLAIN_REFUND_FIELDS,
): ProcessSeed {
  const document = draftDocument({
    nodes: nodesWith(refundFields),
    edges: [
      connect({ source: 'start', target: REVIEW_ID }),
      connect({ source: REVIEW_ID, target: APPROVE_ID }),
      connect({
        source: APPROVE_ID,
        target: CONCLUDE_ID,
        sourceHandle: 'approved',
      }),
      connect({ source: APPROVE_ID, target: 'end', sourceHandle: 'rejected' }),
      connect({ source: CONCLUDE_ID, target: REFUND_ID }),
      connect({ source: REFUND_ID, target: 'end' }),
    ],
  });
  return {
    id: EXPIRY_PROCESS_ID,
    name: EXPIRY_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}
