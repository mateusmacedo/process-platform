import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { textOfPayload } from '../document-payload';
import { blockName } from '../model/block-specs';
import { parseDocument } from '../model/draft';

/** Um nó de uma versão, com o nome que a tela mostra. */
export interface NodeOption {
  readonly id: string;
  readonly name: string;
}

/** O nome do nó na versão; sem nó com esse id, o próprio id, para a célula não ficar em branco. */
export function nodeNameOf(nodes: readonly NodeOption[], id: string): string {
  const node = nodes.find((candidate) => candidate.id === id);
  return node?.name ?? id;
}

/** Os nós do desenho de uma versão, na ordem em que estão no desenho; vazio quando o desenho não se lê. */
export function nodesOfDocument(
  document: ProcessDocumentPayload | null,
): NodeOption[] {
  if (document === null) {
    return [];
  }
  const graph = parseDocument(textOfPayload(document))?.document.graph;
  return (graph?.nodes ?? []).map((node) => ({
    id: node.id,
    name: blockName(node),
  }));
}
