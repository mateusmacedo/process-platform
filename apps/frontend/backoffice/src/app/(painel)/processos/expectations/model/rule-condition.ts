import type { Graph, GraphNode } from '../../model/blocks';
import {
  readCondition,
  type SimpleCondition,
} from '../../model/condition-builder';
import { offeredSteps } from '../../model/data-catalog';

export interface DecisionCondition {
  readonly branchId: string;
  readonly expression: string;
  readonly read: SimpleCondition;
}

/** A primeira condição do bloco que é uma comparação simples. */
export function firstCondition(
  node: GraphNode | undefined,
): DecisionCondition | undefined {
  for (const branch of node?.data.branches ?? []) {
    const expression = branch.condition ?? '';
    const read = readCondition(expression);
    if (read !== undefined) {
      return { branchId: branch.id, expression, read };
    }
  }
  return undefined;
}

export interface StepNodeParams {
  readonly graph: Graph;
  readonly stepKey: string;
}

/** O bloco que as expressões leem pela chave. */
export function stepNode({
  graph,
  stepKey,
}: StepNodeParams): GraphNode | undefined {
  const step = offeredSteps({ graph }).find((item) => item.key === stepKey);
  return graph.nodes.find((node) => node.id === step?.nodeId);
}
