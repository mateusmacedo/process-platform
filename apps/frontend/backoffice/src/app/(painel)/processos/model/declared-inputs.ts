import { isDataKey } from '@/shared/process/data-keys';

import type { GraphNode } from './blocks';

/** Entradas que o subprocesso declara com chave válida. */
export function declaredInputs(node: GraphNode): ReadonlySet<string> {
  const keys = new Set<string>();
  for (const mapping of node.data.dataInputs ?? []) {
    const key = mapping.key.trim();
    if (isDataKey(key)) {
      keys.add(key);
    }
  }
  return keys;
}
