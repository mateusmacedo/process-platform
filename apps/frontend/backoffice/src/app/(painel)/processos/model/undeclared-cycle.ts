import { kindOf } from './block-specs';
import type { Graph } from './blocks';
import { upstreamIds } from './data-catalog';

/** O desenho sem os Laços: o ciclo que resta não passa por nenhum. */
function withoutLoops(graph: Graph): Graph {
  const nodes = graph.nodes.filter((node) => kindOf(node) !== 'loop');
  const kept = new Set(nodes.map((node) => node.id));
  const edges = graph.edges.filter(
    (edge) => kept.has(edge.source) && kept.has(edge.target),
  );
  return { nodes, edges };
}

export interface CycleParams {
  readonly graph: Graph;
  readonly mergeId: string;
}

/** O caminho que sai da Convergência volta a ela sem passar por um Laço. */
export function returnsWithoutLoop({ graph, mergeId }: CycleParams): boolean {
  return upstreamIds({ graph: withoutLoops(graph), nodeId: mergeId }).has(
    mergeId,
  );
}

export interface ClosingEdgeParams {
  readonly graph: Graph;
  readonly source: string;
  readonly target: string;
}

/** A conexão é a volta de um ciclo sem Laço: entra numa Convergência que leva até a origem dela. */
export function closesCycleWithoutLoop({
  graph,
  source,
  target,
}: ClosingEdgeParams): boolean {
  const merge = graph.nodes.find(
    (node) => node.id === target && kindOf(node) === 'merge',
  );
  return (
    merge !== undefined &&
    upstreamIds({ graph: withoutLoops(graph), nodeId: source }).has(target)
  );
}
