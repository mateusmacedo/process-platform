import type { BlockData, GraphNode } from '../../model/blocks';
import { itemKey } from './item-ref';
import type { AssigneeChoice } from './materialize';
import {
  type Assembly,
  type AssemblyStage,
  findNode,
  replaceNode,
} from './materialize-state';

const ASSIGNABLE: ReadonlySet<string> = new Set(['human-task', 'approval']);

export interface AssigneeStage extends AssemblyStage {
  readonly choices: ReadonlyMap<string, AssigneeChoice> | undefined;
}

interface Chosen {
  readonly data: BlockData;
  readonly choice: AssigneeChoice;
}

function chosenData({ data, choice }: Chosen): BlockData {
  const { assignee: _assignee, candidates: _candidates, ...rest } = data;
  if (choice.kind === 'anyMember') {
    return rest;
  }
  return { ...rest, candidates: choice.candidates };
}

interface Settlement {
  readonly assembly: Assembly;
  readonly choices: AssigneeStage['choices'];
  readonly node: GraphNode;
  /** O bloco como a proposta o cita. */
  readonly nodeId: string;
  readonly text: string;
}

// WHY: pendente em bloco novo grava `candidates: []` (ninguém); em bloco que já existia, nada muda sem escolha.
function settle({ assembly, choices, node, nodeId, text }: Settlement): void {
  const choice = choices?.get(itemKey({ nodeId }));
  if (choice !== undefined) {
    const data = chosenData({ data: node.data, choice });
    replaceNode({ assembly, node: { ...node, data } });
    return;
  }
  if (assembly.createdIds.has(node.id)) {
    const data = { ...node.data, candidates: [] };
    replaceNode({ assembly, node: { ...node, data } });
  }
  assembly.pending.push({ kind: 'assignee', ref: { nodeId }, text });
}

export function settleAssignees({
  assembly,
  steps,
  choices,
}: AssigneeStage): void {
  const texts = new Map<string, string>();
  for (const { operation } of steps) {
    if (operation.type === 'setAssignee') {
      texts.set(operation.nodeId, operation.assignee);
    }
  }
  const nodeIds = new Set<string>();
  for (const { operation } of steps) {
    const creates =
      operation.type === 'addStep' || operation.type === 'insertStep';
    if (creates && ASSIGNABLE.has(operation.kind)) {
      nodeIds.add(operation.id);
    }
  }
  for (const nodeId of texts.keys()) {
    nodeIds.add(nodeId);
  }
  for (const nodeId of nodeIds) {
    const node = findNode({ assembly, nodeId });
    if (node !== undefined) {
      const text = texts.get(nodeId) ?? '';
      settle({ assembly, choices, node, nodeId, text });
    }
  }
}
