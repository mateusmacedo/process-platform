import { kindOf } from './block-specs';
import type { BlockKind, GraphNode } from './blocks';

const REPEATABLE_KINDS: ReadonlySet<BlockKind> = new Set([
  'human-task',
  'approval',
]);

/** Diz se o tipo de bloco pode se repetir: só o que abre uma tarefa para uma pessoa. */
export function canRepeat(kind: BlockKind): boolean {
  return REPEATABLE_KINDS.has(kind);
}

/** Diz se a etapa abre uma tarefa por instância, e não uma só. */
export function isRepeated(node: Pick<GraphNode, 'type' | 'data'>): boolean {
  return node.data.repetition !== undefined && canRepeat(kindOf(node));
}
