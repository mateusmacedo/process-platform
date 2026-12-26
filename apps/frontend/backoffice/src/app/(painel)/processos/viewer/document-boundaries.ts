import { exitKey, stepRefOf } from '@/shared/process/step-marks';

import { blockName, kindOf } from '../model/block-specs';
import type { InnerProcess } from '../model/blocks';
import { parseDocument } from '../model/draft';

/** O nome de cada evento de borda do desenho, pela saída da etapa a que ele está preso. */
export type BoundaryNames = ReadonlyMap<string, string>;

export const NO_BOUNDARIES: BoundaryNames = new Map();

interface CollectParams {
  readonly graph: InnerProcess;
  readonly scope?: string;
  readonly names: Map<string, string>;
}

function collect({ graph, scope, names }: CollectParams) {
  for (const node of graph.nodes) {
    const kind = kindOf(node);
    if (kind === 'exception' && node.parentId !== undefined) {
      const stepRef = stepRefOf({ scope, id: node.parentId });
      names.set(exitKey({ stepRef, exitId: node.id }), blockName(node));
    }
    const inner = node.data.process;
    if (kind === 'subprocess' && inner !== undefined) {
      collect({
        graph: inner,
        scope: stepRefOf({ scope, id: node.id }),
        names,
      });
    }
  }
}

/**
 * Os eventos de borda do desenho publicado, inclusive os de dentro dos subprocessos; vazio quando o texto não é um
 * desenho legível.
 *
 * WHY: o fato da etapa resolvida traz o evento que a pessoa acionou como uma saída, só com o id dele.
 */
export function documentBoundaries(documentText: string): BoundaryNames {
  const reading = parseDocument(documentText);
  if (reading === null) {
    return NO_BOUNDARIES;
  }
  const names = new Map<string, string>();
  collect({ graph: reading.document.graph, names });
  return names;
}
