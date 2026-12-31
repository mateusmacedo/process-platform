import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { fieldKey } from '@/shared/process/fields';
import type { Branch, GraphNode } from '../../model/blocks';
import {
  toOperator,
  writeCondition,
  writePresence,
} from '../../model/condition-builder';
import { stepKeys } from '../../model/data-catalog';
import { STEPS_ROOT } from '../../model/expression-roots';
import { readField } from './materialize-fields';
import {
  type Assembly,
  type AssemblyStage,
  findNode,
  replaceNode,
  resolvedId,
} from './materialize-state';
import { literalFor, presenceOf } from './materialize-values';
import { findOffered } from './offered-data';

interface Writing {
  readonly assembly: Assembly;
  readonly operation: SuggestionOperation;
}

function conditionOf({ assembly, operation }: Writing): string | undefined {
  const { dataNodeId, dataKey, operator, value } = operation;
  const source = findNode({ assembly, nodeId: dataNodeId });
  if (source === undefined) {
    return undefined;
  }
  const graph = { nodes: assembly.nodes, edges: assembly.edges };
  const read = readField({
    assembly,
    node: source,
    nodeId: dataNodeId,
    dataKey,
  });
  const offered =
    read === undefined
      ? findOffered({ ...assembly.sources, graph, nodeId: source.id, dataKey })
      : undefined;
  const stepKey = offered?.step.key ?? stepKeys(graph).get(source.id);
  if (stepKey === undefined) {
    return undefined;
  }
  const name =
    read === undefined ? (offered?.data?.key ?? dataKey) : fieldKey(read);
  const type = read?.type ?? offered?.data?.type;
  const filled = presenceOf(operator);
  if (filled !== undefined) {
    const reference = `${STEPS_ROOT}.${stepKey}.${name}`;
    return writePresence({ reference, filled });
  }
  const comparison = toOperator(operator);
  if (comparison === undefined) {
    return undefined;
  }
  return writeCondition({
    stepKey,
    dataKey: name,
    operator: comparison,
    value: literalFor({ type, value }),
  });
}

interface DecisionChange {
  readonly assembly: Assembly;
  readonly node: GraphNode;
  readonly data: Partial<GraphNode['data']>;
}

// WHY: só a decisão criada pela proposta vira automática; a que já existia não muda de modo.
function changeDecision({ assembly, node, data }: DecisionChange): void {
  const automatic = assembly.createdIds.has(node.id) ? { automatic: true } : {};
  replaceNode({
    assembly,
    node: { ...node, data: { ...node.data, ...data, ...automatic } },
  });
}

export function applyComparisons({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    if (operation.type !== 'setBranchComparison') {
      continue;
    }
    const { nodeId, branchId } = operation;
    const node = findNode({ assembly, nodeId });
    if (node === undefined) {
      continue;
    }
    const id = resolvedId({ assembly, ref: { nodeId, branchId } });
    const condition = conditionOf({ assembly, operation });
    if (condition === undefined) {
      assembly.pending.push({ kind: 'condition', ref: { nodeId, branchId } });
      continue;
    }
    const branches = node.data.branches?.map(
      (branch): Branch =>
        branch.id === id ? { ...branch, condition } : branch,
    );
    changeDecision({ assembly, node, data: { branches } });
  }
}

export function applyDefaultBranches({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    if (operation.type !== 'setDefaultBranch') {
      continue;
    }
    const { nodeId, branchId } = operation;
    const node = findNode({ assembly, nodeId });
    if (node === undefined) {
      continue;
    }
    const defaultBranchId = resolvedId({
      assembly,
      ref: { nodeId, branchId },
    });
    changeDecision({ assembly, node, data: { defaultBranchId } });
  }
}

/** O ramo que perdeu a comparação no aceite em parte fica à vista como pendência. */
export function pendingConditions({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    if (operation.type !== 'setBranchComparison') {
      continue;
    }
    const { nodeId, branchId } = operation;
    const id = resolvedId({ assembly, ref: { nodeId, branchId } });
    const node = findNode({ assembly, nodeId });
    if (node?.data.branches?.some((branch) => branch.id === id)) {
      assembly.pending.push({ kind: 'condition', ref: { nodeId, branchId } });
    }
  }
}
