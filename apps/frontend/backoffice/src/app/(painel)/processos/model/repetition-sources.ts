import type { OfferedData, OfferedStep, OfferedType } from './data-catalog';
import { STEPS_ROOT } from './expression-roots';
import type { ListSource } from './list-sources';

const REPEATABLE_TYPES: ReadonlySet<OfferedType> = new Set(['list', 'group']);

/** WHY: o motor só abre uma instância com um texto, um número ou uma linha de valores simples. */
function isRepeatable({ type, payloadList }: OfferedData): boolean {
  return REPEATABLE_TYPES.has(type) && payloadList?.repeatable !== false;
}

/**
 * O que a repetição por item de uma lista sugere: as listas de valores, as linhas dos grupos, as listas da carga de um
 * evento e as que um "para cada" ou outra etapa que se repete deixa.
 */
export function repetitionSources(
  steps: readonly OfferedStep[],
): readonly ListSource[] {
  const sources: ListSource[] = [];
  for (const step of steps) {
    for (const data of step.data) {
      if (isRepeatable(data)) {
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
