import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import type { ProcessRuns } from './execution/process-runs';
import type { ScriptStop } from './execution/run-scripts';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { JsonObject } from './process-service/records';
import type { ProcessWorld } from './process-service/world';

export const PROCESS_ID = 'process-quotation';
export const PROCESS_NAME = 'Cotação de compra';
export const PROCESS_BINDING = `${PROCESS_NAME}, versão 1`;
export const CARD_ID = 'item-1';
export const CARD = 'Item 1';

export const LIST_ID = 'list';
export const LIST_STEP = 'Listar fornecedores';
export const SUPPLIERS_FIELD_ID = 'f-suppliers';
export const SUPPLIERS_LABEL = 'Fornecedores';
export const SUPPLIERS = ['Papelaria Sul', 'Casa do Papel', 'Escritório Já'];

export const QUOTE_ID = 'quote';
export const QUOTE_STEP = 'Pedir cotação';
export const PRICE_LABEL = 'Valor';

export const COMPARE_ID = 'compare';
export const COMPARE_STEP = 'Comparar cotações';

export const APPROVAL_ID = 'approve';
export const APPROVAL_STEP = 'Aprovar a compra';

const LIST_NODE: DraftNode = {
  id: LIST_ID,
  type: 'human-task',
  position: { x: 0, y: 120 },
  data: {
    label: LIST_STEP,
    fields: [
      {
        id: SUPPLIERS_FIELD_ID,
        label: SUPPLIERS_LABEL,
        type: 'list',
        itemType: 'text',
        required: true,
      },
    ],
  },
};

const QUOTE_NODE: DraftNode = {
  id: QUOTE_ID,
  type: 'human-task',
  position: { x: 0, y: 260 },
  data: {
    label: QUOTE_STEP,
    fields: [
      { id: 'f-price', label: PRICE_LABEL, type: 'number', required: true },
    ],
  },
};

const COMPARE_NODE: DraftNode = {
  id: COMPARE_ID,
  type: 'human-task',
  position: { x: 0, y: 400 },
  data: { label: COMPARE_STEP },
};

/**
 * Início > Listar fornecedores > Pedir cotação > Comparar cotações > Fim. Sem a repetição, "Pedir cotação" abre uma
 * tarefa só.
 */
export function quotationDocument(repetition?: JsonObject): JsonObject {
  const quote: DraftNode =
    repetition === undefined
      ? QUOTE_NODE
      : { ...QUOTE_NODE, data: { ...QUOTE_NODE.data, repetition } };
  return draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      LIST_NODE,
      quote,
      COMPARE_NODE,
      endNode({ x: 40, y: 540 }),
    ],
    edges: [
      connect({ source: 'start', target: LIST_ID }),
      connect({ source: LIST_ID, target: QUOTE_ID }),
      connect({ source: QUOTE_ID, target: COMPARE_ID }),
      connect({ source: COMPARE_ID, target: 'end' }),
    ],
  });
}

/** Início > Aprovar a compra (uma instância por candidato, até dois aprovarem) > Comparar cotações > Fim. */
export function approvalDocument(personIds: readonly string[]): JsonObject {
  const approval: DraftNode = {
    id: APPROVAL_ID,
    type: 'approval',
    position: { x: 0, y: 120 },
    data: {
      label: APPROVAL_STEP,
      candidates: personIds.map((id) => ({ kind: 'person', id })),
      repetition: {
        mode: 'parallel',
        source: { kind: 'candidates' },
        completionCondition:
          'size(etapas.aprovar_a_compra.saida.filter(s, s == "Aprovado")) >= 2',
      },
    },
  };
  return draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      approval,
      COMPARE_NODE,
      endNode({ x: 40, y: 540 }),
    ],
    edges: [
      connect({ source: 'start', target: APPROVAL_ID }),
      connect({ source: APPROVAL_ID, target: COMPARE_ID }),
      connect({ source: COMPARE_ID, target: 'end' }),
    ],
  });
}

export interface PublishedRepetition {
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  readonly runs: ProcessRuns;
  readonly document: JsonObject;
  readonly stops: readonly ScriptStop[];
}

/** O processo publicado na versão 1, ligado ao quadro e com o roteiro dado. */
export function seedPublished({
  board,
  processes,
  runs,
  document,
  stops,
}: PublishedRepetition): void {
  processes.seed({
    id: PROCESS_ID,
    name: PROCESS_NAME,
    draft: document,
    versions: [{ document }],
  });
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: PROCESS_ID },
  });
  runs.script({ processId: PROCESS_ID, stops });
}
