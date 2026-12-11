import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { isRecord } from '@/shared/process/stored-values';

function collect(level: unknown, found: Set<string>): void {
  if (!isRecord(level) || !Array.isArray(level.nodes)) {
    return;
  }
  for (const node of level.nodes) {
    const data = isRecord(node) && isRecord(node.data) ? node.data : {};
    const milestone =
      typeof data.milestone === 'string' ? data.milestone.trim() : '';
    if (milestone !== '') {
      found.add(milestone);
    }
    collect(data.process, found);
  }
}

/**
 * Os marcos do desenho de uma versão publicada, na ordem em que aparecem: o `data.milestone` de cada nó, inclusive dos
 * canvases internos dos subprocessos (`data.process`); o processo chamado (`data.called`) fica de fora.
 *
 * NOTE: é a mesma regra do `DocumentMilestones` do serviço `board`, que confere os marcos na ativação do vínculo.
 */
export function versionMilestones(
  document: ProcessDocumentPayload,
): readonly string[] {
  const found = new Set<string>();
  collect(document.graph, found);
  return [...found];
}
