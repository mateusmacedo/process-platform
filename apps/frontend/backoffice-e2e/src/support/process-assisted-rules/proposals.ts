import type { ProposedPart } from '../assistance-service/suggestion-store';

export const BRANCH_REQUEST = 'Vai para a diretoria o pedido acima de mil';
export const BRANCH_UNDERSTANDING =
  'Pedidos acima de R$ 1.000 vão para a diretoria.';
export const CONDITION = 'etapas.pedido.valor > 1000';

export const UNDERSTANDING_PART: ProposedPart = {
  kind: 'understanding',
  understanding: 'Entendi que a regra depende do valor do pedido.',
  sourceExcerpt: BRANCH_REQUEST,
  content: {},
};

interface OperationParams {
  readonly understanding: string;
  readonly sourceExcerpt: string;
  readonly operation: Readonly<Record<string, unknown>>;
}

function operationPart({
  understanding,
  sourceExcerpt,
  operation,
}: OperationParams): ProposedPart {
  return {
    kind: 'operation',
    understanding,
    sourceExcerpt,
    content: { operations: [operation] },
  };
}

export const BRANCH_PART = operationPart({
  understanding: BRANCH_UNDERSTANDING,
  sourceExcerpt: 'acima de mil',
  operation: {
    type: 'setBranchComparison',
    nodeId: 'range',
    branchId: 'alto',
    dataNodeId: 'order',
    dataKey: 'valor',
    operator: '>',
    value: '1000',
  },
});

export const FIELD_PART = operationPart({
  understanding:
    'A justificativa aparece, e é obrigatória, quando há urgência.',
  sourceExcerpt: 'quando for urgente',
  operation: {
    type: 'setFieldRule',
    nodeId: 'order',
    fieldId: 'f-justificativa',
    dataNodeId: 'order',
    dataKey: 'urgente',
    operator: '==',
    value: 'true',
    required: true,
  },
});

export const DEADLINE_PART = operationPart({
  understanding: 'O pedido tem dois dias para ser informado.',
  sourceExcerpt: 'em dois dias',
  operation: { type: 'setDeadline', nodeId: 'order', value: '2 days' },
});
