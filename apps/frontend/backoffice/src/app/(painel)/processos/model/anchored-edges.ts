import type { Graph, GraphNode, LinkData } from './blocks';
import type { ConnectionRequest } from './connections';
import { type EdgeAnchor, type EdgeEnd, withAnchor } from './edge-anchors';
import type { LabeledEdge } from './editing';

/** A ponta que muda e o lugar em que ela se prende. */
export interface AnchoredEnd {
  readonly end: EdgeEnd;
  /** Sem ela, a ponta fica no ponto de ligação do bloco. */
  readonly anchor: EdgeAnchor | undefined;
}

export interface LinkDataChange extends AnchoredEnd {
  readonly data: LinkData | undefined;
}

/** Os dados da conexão com uma das pontas presa em outro lugar; `undefined` quando não sobra nenhum dado. */
export function linkDataWithAnchor(
  change: LinkDataChange,
): LinkData | undefined {
  const { data = {}, end, anchor } = change;
  const { anchors: previous, ...rest } = data;
  const anchors = withAnchor({ anchors: previous, end, anchor });
  if (anchors !== undefined) {
    return { ...rest, anchors };
  }
  return Object.keys(rest).length === 0 ? undefined : rest;
}

/** Uma ligação pedida pelo canvas, com os dados que a conexão passa a ter. */
export type AnchoredConnection<C extends ConnectionRequest> = C &
  Pick<LabeledEdge, 'data'>;

export interface AnchoredConnectionParams<C extends ConnectionRequest>
  extends AnchoredEnd {
  readonly connection: C;
  /** Os dados de antes, na conexão que muda de ponta; a nova não tem nenhum. */
  readonly data?: LinkData;
}

/** A ligação com a ponta solta presa no lugar escolhido; a outra ponta fica como estava. */
export function anchoredConnection<C extends ConnectionRequest>(
  params: AnchoredConnectionParams<C>,
): AnchoredConnection<C> {
  const { connection, data, end, anchor } = params;
  return { ...connection, data: linkDataWithAnchor({ data, end, anchor }) };
}

export interface UpdateEdgeAnchorParams<
  N extends GraphNode,
  E extends LabeledEdge,
> extends AnchoredEnd {
  readonly graph: Graph<N, E>;
  readonly edgeId: string;
}

/** Prende uma ponta da conexão num lugar da borda, ou a devolve ao ponto de ligação do bloco. */
export function updateEdgeAnchor<N extends GraphNode, E extends LabeledEdge>(
  params: UpdateEdgeAnchorParams<N, E>,
): Graph<N, E> {
  const { graph, edgeId, end, anchor } = params;
  const edges: E[] = [];
  let found = false;
  for (const edge of graph.edges) {
    if (edge.id === edgeId) {
      found = true;
      const data = linkDataWithAnchor({ data: edge.data, end, anchor });
      edges.push({ ...edge, data });
    } else {
      edges.push(edge);
    }
  }
  return found ? { nodes: graph.nodes, edges } : graph;
}

/** Os dados de cada trecho de uma conexão dividida por um bloco. */
export interface SplitLinkData {
  /** O trecho que sai da origem antiga. */
  readonly incoming: LinkData | undefined;
  /** O trecho que chega ao destino antigo. */
  readonly outgoing: LinkData | undefined;
}

/** Cada trecho fica com a ponta dele; o rótulo segue com o que sai da origem. */
export function splitLinkData(data: LinkData | undefined): SplitLinkData {
  return {
    incoming: linkDataWithAnchor({ data, end: 'target', anchor: undefined }),
    outgoing: linkDataWithAnchor({
      data: undefined,
      end: 'target',
      anchor: data?.anchors?.target,
    }),
  };
}
