import { blockName, kindOf } from './block-specs';
import type { BlockData, GraphNode } from './blocks';
import {
  activitySize,
  boundaryPlace,
  type MeasuredNode,
} from './boundary-place';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
  hasEventDefinitions,
} from './declarations';
import type { AnchorSide } from './edge-anchors';
import { definitionsSummary } from './event-types';
import { ANY_ERROR_LABEL } from './ports';

export interface ExceptionTextParams {
  readonly data: BlockData;
  /** De onde vêm os nomes do que a borda captura. */
  readonly declarations?: Declarations;
}

/** O gatilho da borda em poucas palavras, como "Tempo: após 3 dias" ou "Erro: Pagamento recusado". */
export function exceptionTriggerText({
  data,
  declarations = EMPTY_DECLARATIONS,
}: ExceptionTextParams): string {
  return hasEventDefinitions(data)
    ? definitionsSummary(data, declarations)
    : ANY_ERROR_LABEL;
}

/** A ligação de uma exceção com a etapa a que está presa. */
export interface ExceptionLink {
  readonly ownerId: string;
  readonly ownerName: string;
  /** Posição na fila do lado em que ela está, da direita para a esquerda; os rótulos se empilham por ela. */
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

/** Os lados em que os eventos de borda ficam em fila, com os rótulos empilhados. */
const QUEUED_SIDES: ReadonlySet<AnchorSide> = new Set(['top', 'bottom']);

/** A ligação de cada exceção do nível com a etapa dona, pelo id da exceção; a exceção sem dona fica de fora. */
export function exceptionLinks(
  nodes: readonly MeasuredNode[],
): Map<string, ExceptionLink> {
  const links = new Map<string, ExceptionLink>();
  for (const owner of nodes) {
    const activity = activitySize(owner);
    const queues = new Map<AnchorSide, number>();
    for (const node of exceptionsOf({ nodes, ownerId: owner.id })) {
      const { side } = boundaryPlace({ position: node.position, activity });
      const slot = queues.get(side) ?? 0;
      queues.set(side, slot + 1);
      links.set(node.id, {
        ownerId: owner.id,
        ownerName: blockName(owner),
        slot: QUEUED_SIDES.has(side) ? slot : 0,
      });
    }
  }
  return links;
}
