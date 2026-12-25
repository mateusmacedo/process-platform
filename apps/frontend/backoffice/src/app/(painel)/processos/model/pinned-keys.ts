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

/** As chaves que a escolha grava: a do bloco e a do campo, cada uma só quando ainda não está escrita. */
export interface KeysToPin {
  readonly stepKey?: string;
  readonly fieldKey?: string;
}

/**
 * As chaves sugeridas pelo nome que a expressão passa a citar: escritas, renomear o bloco ou o campo não a quebra.
 *
 * NOTE: a chave da captura de um evento ou da mensagem recebida já é escrita; ela não é a chave do bloco.
 */
export function keysToPin<N extends GraphNode, E extends GraphEdge>({
  graph,
  pick,
}: PinKeysParams<N, E>): KeysToPin {
  const { nodeId, stepKey, dataKey, fieldId } = pick;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  const suggested =
    !isDataKey(node?.data.key?.trim()) &&
    stepKeys(graph).get(nodeId) === stepKey;
  const field = node?.data.fields?.find(
    (candidate) => candidate.id === fieldId,
  );
  const unwritten = field !== undefined && !isDataKey(field.key?.trim());
  return {
    ...(suggested ? { stepKey } : {}),
    ...(unwritten ? { fieldKey: dataKey } : {}),
  };
}

/** O desenho com as chaves do dado escolhido gravadas. */
export function withPinnedKeys<N extends GraphNode, E extends GraphEdge>({
  graph,
  pick,
}: PinKeysParams<N, E>): Graph<N, E> {
  const { nodeId, fieldId } = pick;
  const { stepKey, fieldKey } = keysToPin({ graph, pick });
  const pinned =
    stepKey === undefined
      ? graph
      : updateBlockData({ graph, nodeId, patch: { key: stepKey } });
  return fieldKey === undefined || fieldId === undefined
    ? pinned
    : updateStepField({
        graph: pinned,
        nodeId,
        fieldId,
        patch: { key: fieldKey },
      });
}
