import { kindOf } from '../../model/block-specs';
import type { Duration, GraphNode } from '../../model/blocks';
import { isDuration } from '../../model/fields';
import { type AssemblyStage, findNode, replaceNode } from './materialize-state';

const SUGGESTED_DURATION = /^(\d+) ([a-z]+)$/;

/** O `value` de `setDeadline` (`2 days`: 1 a 999 e a unidade); `undefined` para outra forma. */
export function readSuggestedDuration(value: string): Duration | undefined {
  const match = SUGGESTED_DURATION.exec(value);
  if (match === null) {
    return undefined;
  }
  const [, amount = '', unit = ''] = match;
  const duration = { amount: Number(amount), unit };
  return isDuration(duration) ? duration : undefined;
}

/** Onde o bloco guarda o prazo; `undefined` para o tipo que não tem. */
export function deadlinePropertyOf(
  node: GraphNode,
): 'dueIn' | 'deadline' | undefined {
  const kind = kindOf(node);
  if (kind === 'human-task' || kind === 'approval') {
    return 'dueIn';
  }
  return kind === 'wait-event' ? 'deadline' : undefined;
}

export interface DeadlineChange {
  readonly node: GraphNode;
  readonly duration: Duration;
}

/** O mesmo nó quando o tipo não tem prazo ou o prazo já é esse. */
export function withDeadline({ node, duration }: DeadlineChange): GraphNode {
  const property = deadlinePropertyOf(node);
  if (property === undefined) {
    return node;
  }
  const current = node.data[property];
  const unchanged =
    current?.amount === duration.amount && current.unit === duration.unit;
  if (unchanged) {
    return node;
  }
  return { ...node, data: { ...node.data, [property]: duration } };
}

/** Grava o prazo de cada `setDeadline`: `dueIn` na tarefa humana e na aprovação, `deadline` na espera de evento. */
export function applyDeadlines({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    if (operation.type !== 'setDeadline') {
      continue;
    }
    const node = findNode({ assembly, nodeId: operation.nodeId });
    const duration = readSuggestedDuration(operation.value);
    if (node === undefined || duration === undefined) {
      continue;
    }
    replaceNode({ assembly, node: withDeadline({ node, duration }) });
  }
}
