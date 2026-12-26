import type { DataMapping, Graph, GraphEdge, GraphNode } from './blocks';
import { updateBlockData } from './editing';

/** Qual lista de dados do subprocesso: as entradas ou as saídas. */
export type MappingList = 'dataInputs' | 'dataOutputs';

interface ListParams<N extends GraphNode, E extends GraphEdge> {
  readonly graph: Graph<N, E>;
  readonly nodeId: string;
  readonly list: MappingList;
}

interface ChangeParams<N extends GraphNode, E extends GraphEdge>
  extends ListParams<N, E> {
  readonly change: (mappings: readonly DataMapping[]) => readonly DataMapping[];
}

// NOTE: a lista vazia fica sem valor, e o rascunho gravado sai igual ao de quem nunca criou um dado.
function withMappings<N extends GraphNode, E extends GraphEdge>(
  params: ChangeParams<N, E>,
): Graph<N, E> {
  const { graph, nodeId, list, change } = params;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  if (!node) {
    return graph;
  }
  const current = node.data[list] ?? [];
  const mappings = change(current);
  const unchanged =
    mappings.length === current.length &&
    mappings.every((mapping, index) => mapping === current[index]);
  if (unchanged) {
    return graph;
  }
  const patch = { [list]: mappings.length > 0 ? mappings : undefined };
  return updateBlockData({ graph, nodeId, patch });
}

export interface AddMappingParams<N extends GraphNode, E extends GraphEdge>
  extends ListParams<N, E> {
  readonly createId: () => string;
  /** A chave já escolhida; sem ela, a pessoa a escreve. */
  readonly key?: string;
}

/** Dado novo no fim da lista, ainda sem expressão: a validação aponta o que falta. */
export function addMapping<N extends GraphNode, E extends GraphEdge>(
  params: AddMappingParams<N, E>,
): Graph<N, E> {
  const { createId, key = '' } = params;
  return withMappings({
    ...params,
    change: (mappings) => [
      ...mappings,
      { id: createId(), key, expression: '' },
    ],
  });
}

/** O que dá para mudar num dado; o id, que identifica a linha na tela, não muda. */
export type MappingPatch = Partial<Omit<DataMapping, 'id'>>;

export interface UpdateMappingParams<N extends GraphNode, E extends GraphEdge>
  extends ListParams<N, E> {
  readonly mappingId: string;
  readonly patch: MappingPatch;
}

export function updateMapping<N extends GraphNode, E extends GraphEdge>(
  params: UpdateMappingParams<N, E>,
): Graph<N, E> {
  const { mappingId, patch } = params;
  return withMappings({
    ...params,
    change: (mappings) =>
      mappings.map((mapping) =>
        mapping.id === mappingId ? { ...mapping, ...patch } : mapping,
      ),
  });
}

export interface RemoveMappingParams<N extends GraphNode, E extends GraphEdge>
  extends ListParams<N, E> {
  readonly mappingId: string;
}

export function removeMapping<N extends GraphNode, E extends GraphEdge>(
  params: RemoveMappingParams<N, E>,
): Graph<N, E> {
  const { mappingId } = params;
  return withMappings({
    ...params,
    change: (mappings) =>
      mappings.filter((mapping) => mapping.id !== mappingId),
  });
}
