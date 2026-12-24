import { blockName, kindOf } from './block-specs';
import type { BlockData, GraphNode } from './blocks';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
  hasEventDefinitions,
} from './declarations';
import { definitionsSummary } from './event-types';
import { formatDuration } from './fields';
import { EXCEPTION_LABEL } from './ports';

export interface ExceptionTextParams {
  readonly data: BlockData;
  /** De onde vêm os nomes do que a borda captura. */
  readonly declarations?: Declarations;
}

/** O gatilho da exceção em poucas palavras, como "Tempo esgotado, após 3 dias" ou "Erro: Pagamento recusado". */
export function exceptionTriggerText({
  data,
  declarations = EMPTY_DECLARATIONS,
}: ExceptionTextParams): string {
  const trigger = data.exceptionTrigger ?? 'error';
  if (trigger === 'error' && hasEventDefinitions(data)) {
    return definitionsSummary(data, declarations);
  }
  const text = EXCEPTION_LABEL[trigger];
  if (trigger === 'timeout' && data.timeout) {
    return `${text}, após ${formatDuration(data.timeout)}`;
  }
  return text;
}

/** A ligação de uma exceção com a etapa a que está presa. */
export interface ExceptionLink {
  readonly ownerId: string;
  readonly ownerName: string;
  /** Posição entre as exceções da mesma etapa, da direita para a esquerda; os rótulos se empilham por ela. */
  readonly slot: number;
}

interface ExceptionsOfParams<N extends GraphNode> {
  readonly nodes: readonly N[];
  readonly ownerId: string;
}

/** As exceções presas à etapa, da direita para a esquerda, como aparecem na borda dela. */
export function exceptionsOf<N extends GraphNode>(
  params: ExceptionsOfParams<N>,
): N[] {
  const { nodes, ownerId } = params;
  const attached = nodes.filter(
    (node) => node.parentId === ownerId && kindOf(node) === 'exception',
  );
  return attached.sort((a, b) => b.position.x - a.position.x);
}

/** A ligação de cada exceção do nível com a etapa dona, pelo id da exceção; a exceção sem dona fica de fora. */
export function exceptionLinks(
  nodes: readonly GraphNode[],
): Map<string, ExceptionLink> {
  const links = new Map<string, ExceptionLink>();
  for (const owner of nodes) {
    const attached = exceptionsOf({ nodes, ownerId: owner.id });
    for (const [slot, node] of attached.entries()) {
      links.set(node.id, {
        ownerId: owner.id,
        ownerName: blockName(owner),
        slot,
      });
    }
  }
  return links;
}
