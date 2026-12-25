/** As chaves que uma expressão passa a citar, gravadas no desenho para o nome poder mudar depois. */

import { isDataKey } from '@/shared/process/data-keys';

import type { Graph, GraphEdge, GraphNode } from './blocks';
import { stepKeys } from './data-catalog';
import { updateBlockData } from './editing';
import { updateStepField } from './step-fields';

/** Um dado escolhido para uma expressão, com o bloco e o campo de onde ele vem. */
export interface DataPick {
  readonly nodeId: string;
  readonly stepKey: string;
  readonly dataKey: string;
  readonly fieldId?: string;
}

export interface PinKeysParams<N extends GraphNode, E extends GraphEdge> {
  readonly graph: Graph<N, E>;
  readonly pick: DataPick;
}

/**
 * O desenho com as chaves do dado escolhido: a sugerida pelo nome vira a escrita, e renomear o bloco ou o campo não
 * quebra a expressão.
 *
 * NOTE: a chave da captura de um evento ou da mensagem recebida já é escrita; ela não é a chave do bloco.
 */
export function withPinnedKeys<N extends GraphNode, E extends GraphEdge>({
  graph,
  pick,
}: PinKeysParams<N, E>): Graph<N, E> {
  const { nodeId, stepKey, dataKey, fieldId } = pick;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  if (node === undefined) {
    return graph;
  }
  const suggested =
    !isDataKey(node.data.key?.trim()) &&
    stepKeys(graph).get(nodeId) === stepKey;
  const pinned = suggested
    ? updateBlockData({ graph, nodeId, patch: { key: stepKey } })
    : graph;
  const field = node.data.fields?.find((candidate) => candidate.id === fieldId);
  if (field === undefined || isDataKey(field.key?.trim())) {
    return pinned;
  }
  return updateStepField({
    graph: pinned,
    nodeId,
    fieldId: field.id,
    patch: { key: dataKey },
  });
}
