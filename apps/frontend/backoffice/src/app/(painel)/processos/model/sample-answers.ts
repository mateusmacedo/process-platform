import type { SimulationAnswer } from '@/shared/api/process-simulation-contract';
import type { ProcessDocument } from './document';

/**
 * Os campos respondidos que nenhum bloco do desenho declara mais. NOTE: o serviço os ignora em silêncio, e sem esta
 * lista a pessoa não saberia que o conjunto ficou para trás.
 */
export function answersWithoutField(
  document: ProcessDocument,
  answers: readonly SimulationAnswer[],
): readonly string[] {
  const declared = new Set<string>();
  for (const node of document.graph.nodes) {
    for (const field of node.data.fields ?? []) {
      declared.add(field.id);
    }
  }
  const missing = new Set<string>();
  for (const answer of answers) {
    const values = 'values' in answer ? (answer.values ?? {}) : {};
    for (const fieldId of Object.keys(values)) {
      if (!declared.has(fieldId)) {
        missing.add(fieldId);
      }
    }
  }
  return [...missing];
}
