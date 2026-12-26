import { kindOf } from './block-specs';
import type { Graph } from './blocks';
import type { OfferedStep } from './data-catalog';
import { STEPS_ROOT } from './expression-roots';

/** Um campo de lista de um bloco anterior, que o "para cada" pode percorrer. */
export interface ListSource {
  /** O caminho que o "para cada" grava em `source`: `etapas.<bloco>.<campo>`. */
  readonly path: string;
  /** Nome para a pessoa: o do bloco e o do campo. */
  readonly label: string;
  readonly nodeId: string;
  readonly stepKey: string;
  readonly dataKey: string;
  readonly fieldId?: string;
}

export interface ListSourcesParams {
  readonly graph: Graph;
  /** Os blocos por onde o fluxo passa antes do "para cada", com o que cada um oferece. */
  readonly steps: readonly OfferedStep[];
}

/**
 * As listas que o "para cada" pode percorrer: os campos do tipo lista de valores dos blocos anteriores e os dados da
 * etapa que se repete.
 *
 * WHY: o resultado de outro "para cada" e a lista da carga de um evento também são listas, mas não são um campo de
 * lista, e a regra `for-each-source-not-list` do `process` os recusa como fonte (ADR 0041).
 */
export function listSources({ graph, steps }: ListSourcesParams): ListSource[] {
  const forEachIds = new Set<string>();
  for (const node of graph.nodes) {
    if (kindOf(node) === 'for-each') {
      forEachIds.add(node.id);
    }
  }
  const sources: ListSource[] = [];
  for (const step of steps) {
    if (forEachIds.has(step.nodeId)) {
      continue;
    }
    for (const data of step.data) {
      if (data.type === 'list' && data.payloadList === undefined) {
        sources.push({
          path: `${STEPS_ROOT}.${step.key}.${data.key}`,
          label: `${step.name}: ${data.label}`,
          nodeId: step.nodeId,
          stepKey: step.key,
          dataKey: data.key,
          fieldId: data.fieldId,
        });
      }
    }
  }
  return sources;
}
