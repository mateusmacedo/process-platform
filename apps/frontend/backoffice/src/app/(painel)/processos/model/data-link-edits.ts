import { blockName } from './block-specs';
import type { Graph, GraphEdge, GraphNode } from './blocks';
import { connectionProblem } from './connections';
import {
  type DataUse,
  dataUsesOf,
  isDataObject,
  settledLink,
} from './data-links';
import type { LabeledEdge } from './editing';

/** A etapa que lê ou grava um objeto de dados, com a ligação que diz isso. */
export interface LinkedStep {
  readonly edgeId: string;
  readonly nodeId: string;
  readonly name: string;
}

export interface ObjectUseParams {
  readonly graph: Graph;
  readonly objectId: string;
  readonly use: DataUse;
}

interface StepEndParams extends Omit<ObjectUseParams, 'graph'> {
  readonly edge: GraphEdge;
}

/** A etapa na outra ponta da ligação, quando ela sai do objeto (leitura) ou chega nele (gravação). */
function stepEnd({ edge, objectId, use }: StepEndParams): string | undefined {
  const [objectEnd, otherEnd] =
    use === 'read' ? [edge.source, edge.target] : [edge.target, edge.source];
  return objectEnd === objectId ? otherEnd : undefined;
}

/** As etapas que leem ou que gravam o objeto, na ordem em que foram ligadas. */
export function linkedSteps(params: ObjectUseParams): LinkedStep[] {
  const { graph, objectId, use } = params;
  const steps: LinkedStep[] = [];
  for (const edge of graph.edges) {
    const nodeId = stepEnd({ edge, objectId, use });
    const node = graph.nodes.find((candidate) => candidate.id === nodeId);
    if (node !== undefined) {
      steps.push({ edgeId: edge.id, nodeId: node.id, name: blockName(node) });
    }
  }
  return steps;
}

/** As etapas do mesmo canvas que ainda podem ler ou gravar o objeto. */
export function linkableSteps(params: ObjectUseParams): GraphNode[] {
  const { graph, use } = params;
  const linked = new Set(linkedSteps(params).map((step) => step.nodeId));
  return graph.nodes.filter(
    (node) => dataUsesOf(node).includes(use) && !linked.has(node.id),
  );
}

export interface LinkDataParams<N extends GraphNode> {
  readonly graph: Graph<N, LabeledEdge>;
  readonly objectId: string;
  readonly stepId: string;
  readonly use: DataUse;
  readonly createId: () => string;
}

/** Liga a etapa ao objeto, para ler ou para gravar; se as regras não deixarem, devolve o próprio grafo. */
export function linkData<N extends GraphNode>(
  params: LinkDataParams<N>,
): Graph<N, LabeledEdge> {
  const { graph, objectId, stepId, use, createId } = params;
  const object = graph.nodes.find((node) => node.id === objectId);
  const link =
    use === 'read'
      ? { source: objectId, target: stepId }
      : { source: stepId, target: objectId };
  if (
    object === undefined ||
    !isDataObject(object) ||
    connectionProblem({ graph, connection: link }) !== null
  ) {
    return graph;
  }
  const edge = { id: createId(), ...settledLink({ graph, link }) };
  return { nodes: graph.nodes, edges: [...graph.edges, edge] };
}

export interface RemoveEdgeParams<N extends GraphNode, E extends GraphEdge> {
  readonly graph: Graph<N, E>;
  readonly edgeId: string;
}

export function removeEdge<N extends GraphNode, E extends GraphEdge>({
  graph,
  edgeId,
}: RemoveEdgeParams<N, E>): Graph<N, E> {
  const edges = graph.edges.filter((edge) => edge.id !== edgeId);
  return edges.length === graph.edges.length
    ? graph
    : { nodes: graph.nodes, edges };
}
