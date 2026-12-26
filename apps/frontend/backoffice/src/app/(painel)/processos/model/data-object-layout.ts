import type { Graph, GraphNode, Point } from './blocks';
import { isDataObject } from './data-links';

export interface FollowingObjectsParams {
  readonly graph: Graph;
  /** Onde cada etapa ficou depois de organizar o desenho. */
  readonly positions: ReadonlyMap<string, Point>;
}

interface MovedStepParams extends FollowingObjectsParams {
  readonly object: GraphNode;
}

/** Quanto andou a primeira etapa a que o objeto está ligado; a exceção anda com a etapa dona. */
function stepShift(params: MovedStepParams): Point | undefined {
  const { graph, positions, object } = params;
  const edge = graph.edges.find(
    ({ source, target }) => source === object.id || target === object.id,
  );
  const stepId = edge?.source === object.id ? edge.target : edge?.source;
  const step = graph.nodes.find((node) => node.id === stepId);
  const moved =
    step?.parentId === undefined
      ? step
      : graph.nodes.find((node) => node.id === step.parentId);
  const after = moved === undefined ? undefined : positions.get(moved.id);
  if (moved === undefined || after === undefined) {
    return undefined;
  }
  return { x: after.x - moved.position.x, y: after.y - moved.position.y };
}

/**
 * Onde cada objeto de dados fica depois de as etapas mudarem de lugar: à mesma distância da primeira etapa a que está
 * ligado. O objeto sem ligação fica onde estava, fora do resultado.
 */
export function followingObjects(
  params: FollowingObjectsParams,
): ReadonlyMap<string, Point> {
  const followed = new Map<string, Point>();
  for (const object of params.graph.nodes) {
    const shift = isDataObject(object)
      ? stepShift({ ...params, object })
      : undefined;
    if (shift !== undefined) {
      const { x, y } = object.position;
      followed.set(object.id, { x: x + shift.x, y: y + shift.y });
    }
  }
  return followed;
}
