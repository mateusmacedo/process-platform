/**
 * O gatilho do evento de borda, que no formato atual são as definições de evento dele. Os campos do formato anterior,
 * `exceptionTrigger` e `timeout`, só são lidos: o prazo vira uma definição de tempo.
 */

import { kindOf } from './block-specs';
import type { BlockData, Duration, GraphNode } from './blocks';
import {
  type EventCarrier,
  hasEventDefinitions,
  type TimerEventDefinition,
} from './declarations';
import { writeDuration } from './iso-time';

/**
 * O gatilho gravado ao lado das definições: a borda sem nenhuma captura qualquer erro, e o `process` só a aceita com o
 * gatilho escrito; a que tem definição vale por ela.
 */
export function boundaryTrigger(
  carrier: EventCarrier,
): Pick<BlockData, 'exceptionTrigger'> {
  return {
    exceptionTrigger: hasEventDefinitions(carrier) ? undefined : 'error',
  };
}

// WHY: o id sai do bloco, e não de um sorteio, para o mesmo desenho lido duas vezes dar o mesmo texto.
function timeoutDefinition(
  nodeId: string,
  timeout: Duration | undefined,
): TimerEventDefinition {
  const definition = { id: `${nodeId}-timer`, type: 'timer' } as const;
  return timeout === undefined
    ? definition
    : { ...definition, timeDuration: writeDuration(timeout) };
}

/** O evento de borda no formato atual; os demais blocos, e a borda que já está nele, voltam como estão. */
export function currentBoundary(node: GraphNode): GraphNode {
  const { exceptionTrigger, timeout, ...data } = node.data;
  if (kindOf(node) !== 'exception' || exceptionTrigger === undefined) {
    return node;
  }
  if (exceptionTrigger === 'timeout') {
    const eventDefinitions = [
      ...(data.eventDefinitions ?? []),
      timeoutDefinition(node.id, timeout),
    ];
    return { ...node, data: { ...data, eventDefinitions } };
  }
  return hasEventDefinitions(data) ? { ...node, data } : node;
}
