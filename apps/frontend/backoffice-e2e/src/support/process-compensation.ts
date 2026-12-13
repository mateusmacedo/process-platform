import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const COMPENSATION_PROCESS_ID = 'process-compensation';
export const COMPENSATION_PROCESS = 'Contrato com compensação';
export const REVIEW_CONTRACT_ID = 'contract-review';
export const REGISTER_CONTRACT_ID = 'contract-register';
export const SIGN_CONTRACT_ID = 'contract-sign';
export const REVIEW_CONTRACT_STEP = 'Revisar o contrato';
export const REGISTER_CONTRACT_STEP = 'Registrar o contrato';
export const SIGN_CONTRACT_STEP = 'Assinar o contrato';
export const UNDO_REVIEW = 'Reabrir a minuta no sistema jurídico.';
export const UNDO_REGISTER = 'Remover o registro do contrato no cartório.';

export const CHARGE_PROCESS_ID = 'process-charge';
export const CHARGE_PROCESS = 'Cobrança com compensação';
export const CHARGE_ID = 'charge';
export const RECEIPT_ID = 'receipt';
export const CHARGE_STEP = 'Registrar a cobrança';
export const RECEIPT_STEP = 'Emitir o recibo';
export const UNDO_CHARGE = 'Estornar a cobrança no banco.';

const CONTRACT_NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: REVIEW_CONTRACT_ID,
    type: 'human-task',
    position: { x: 0, y: 120 },
    data: { label: REVIEW_CONTRACT_STEP, compensation: UNDO_REVIEW },
  },
  {
    id: REGISTER_CONTRACT_ID,
    type: 'human-task',
    position: { x: 0, y: 240 },
    data: { label: REGISTER_CONTRACT_STEP, compensation: UNDO_REGISTER },
  },
  {
    id: SIGN_CONTRACT_ID,
    type: 'human-task',
    position: { x: 0, y: 360 },
    data: { label: SIGN_CONTRACT_STEP },
  },
  endNode({ x: 40, y: 520 }),
];

/**
 * Início > "Revisar o contrato" > "Registrar o contrato" > "Assinar o contrato" > Fim. As duas primeiras têm
 * `compensation` (o que desfazer se o processo for cancelado depois de concluídas); a terceira, não. Publicado na versão 1.
 */
export function contractProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: CONTRACT_NODES,
    edges: [
      connect({ source: 'start', target: REVIEW_CONTRACT_ID }),
      connect({ source: REVIEW_CONTRACT_ID, target: REGISTER_CONTRACT_ID }),
      connect({ source: REGISTER_CONTRACT_ID, target: SIGN_CONTRACT_ID }),
      connect({ source: SIGN_CONTRACT_ID, target: 'end' }),
    ],
  });
  return {
    id: COMPENSATION_PROCESS_ID,
    name: COMPENSATION_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}

const CHARGE_NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: CHARGE_ID,
    type: 'human-task',
    position: { x: 0, y: 120 },
    data: { label: CHARGE_STEP, compensation: UNDO_CHARGE },
  },
  {
    id: RECEIPT_ID,
    type: 'human-task',
    position: { x: 0, y: 240 },
    data: { label: RECEIPT_STEP },
  },
  endNode({ x: 40, y: 400 }),
];

/**
 * O processo que a filha executa nos specs de compensação: "Registrar a cobrança" (com `compensation`) e "Emitir o
 * recibo". Publicado na versão 1.
 */
export function chargeProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: CHARGE_NODES,
    edges: [
      connect({ source: 'start', target: CHARGE_ID }),
      connect({ source: CHARGE_ID, target: RECEIPT_ID }),
      connect({ source: RECEIPT_ID, target: 'end' }),
    ],
  });
  return {
    id: CHARGE_PROCESS_ID,
    name: CHARGE_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}
