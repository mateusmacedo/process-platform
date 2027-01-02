import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { citedPieces } from './cited-text';
import { type ItemRef, itemKey } from './item-ref';
import type { ProposalStep } from './proposal-steps';

export interface SelectStepsParams {
  readonly steps: readonly ProposalStep[];
  /** O que a pessoa desmarcou: blocos e campos; o ramo acompanha a decisão. */
  readonly excluded: readonly ItemRef[];
}

export interface StepSelection {
  readonly steps: readonly ProposalStep[];
  /** O que sai junto com o desmarcado, para a tela mostrar antes de confirmar. */
  readonly dropped: readonly ProposalStep[];
}

interface Gone {
  readonly nodes: ReadonlySet<string>;
  readonly fields: ReadonlySet<string>;
  /** Os nomes pelos quais uma regra ou uma comparação lê um campo retirado: o id e a chave. */
  readonly readNames: ReadonlySet<string>;
}

function goneItems({ steps, excluded }: SelectStepsParams): Gone {
  const nodes = new Set<string>();
  const fields = new Set<string>();
  const readNames = new Set<string>();
  for (const { nodeId, branchId, fieldId } of excluded) {
    if (fieldId !== undefined) {
      fields.add(itemKey({ nodeId, fieldId }));
      readNames.add(itemKey({ nodeId, fieldId }));
    } else if (branchId === undefined) {
      nodes.add(nodeId);
    }
  }
  for (const { operation } of steps) {
    const { type, id, nodeId, key } = operation;
    const removed = fields.has(itemKey({ nodeId, fieldId: id }));
    if (type === 'addField' && removed && key !== '') {
      readNames.add(itemKey({ nodeId, fieldId: key }));
    }
  }
  return { nodes, fields, readNames };
}

interface OperationCheck {
  readonly operation: SuggestionOperation;
  readonly gone: Gone;
}

function citesGone({ operation, gone }: OperationCheck): boolean {
  return citedPieces(operation.value).some(
    (piece) =>
      piece.kind === 'data' &&
      (gone.nodes.has(piece.nodeId) ||
        gone.readNames.has(
          itemKey({ nodeId: piece.nodeId, fieldId: piece.dataKey }),
        )),
  );
}

function dependsOnGone({ operation, gone }: OperationCheck): boolean {
  const { type, id, nodeId, targetId, fieldId, dataNodeId, dataKey } =
    operation;
  const reads = (source: string) =>
    gone.readNames.has(itemKey({ nodeId: source, fieldId: dataKey }));
  switch (type) {
    case 'addStep':
    case 'insertStep':
      return gone.nodes.has(id);
    case 'addField':
      return (
        gone.nodes.has(nodeId) ||
        gone.fields.has(itemKey({ nodeId, fieldId: id }))
      );
    case 'connect':
    case 'reconnect':
      return gone.nodes.has(nodeId) || gone.nodes.has(targetId);
    case 'setActivityInput':
      return gone.nodes.has(nodeId) || citesGone({ operation, gone });
    case 'setBranchComparison':
      return (
        gone.nodes.has(nodeId) ||
        gone.nodes.has(dataNodeId) ||
        reads(dataNodeId)
      );
    case 'setFieldRule':
      return (
        gone.nodes.has(nodeId) ||
        gone.fields.has(itemKey({ nodeId, fieldId })) ||
        reads(nodeId)
      );
    default:
      return gone.nodes.has(nodeId);
  }
}

/** O fecho de dependências do aceite em parte: ligações, campos, regras, comparações e responsável. */
export function selectSteps(params: SelectStepsParams): StepSelection {
  const gone = goneItems(params);
  const steps: ProposalStep[] = [];
  const dropped: ProposalStep[] = [];
  for (const step of params.steps) {
    const leaves = dependsOnGone({ operation: step.operation, gone });
    (leaves ? dropped : steps).push(step);
  }
  return { steps, dropped };
}
