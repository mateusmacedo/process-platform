/**
 * O tempo do bloco Esperar, que no formato atual é uma definição de evento, a mesma da borda. Os campos do formato
 * anterior, `timerMode`, `duration` e `until`, só são lidos.
 */

import { kindOf } from './block-specs';
import type { BlockData, GraphNode } from './blocks';
import { hasEventDefinitions, type TimerEventDefinition } from './declarations';
import { writeDuration } from './iso-time';
import type { TimerTime } from './timer-definition';
import { withTimerTime } from './timer-definition';

type LegacyTime = Pick<BlockData, 'timerMode' | 'duration' | 'until'>;

// WHY: a data passa como está. Sem o fuso, o `process` a lê em UTC nos dois formatos, e completar com o do navegador
// mudaria a hora em que a espera vence.
function legacyTime({
  timerMode,
  duration,
  until,
}: LegacyTime): TimerTime | undefined {
  if (timerMode === 'until') {
    return until === undefined ? undefined : { kind: 'date', text: until };
  }
  return duration === undefined
    ? undefined
    : { kind: 'duration', text: writeDuration(duration) };
}

// WHY: o id sai do bloco, e não de um sorteio, para o mesmo desenho lido duas vezes dar o mesmo texto.
function legacyDefinition(
  nodeId: string,
  legacy: LegacyTime,
): TimerEventDefinition {
  const definition = { id: `${nodeId}-timer`, type: 'timer' } as const;
  const time = legacyTime(legacy);
  return time === undefined ? definition : withTimerTime(definition, time);
}

/**
 * O bloco Esperar no formato atual; os demais blocos, e o que já está nele, voltam como estão. Com a definição ao lado
 * dos campos anteriores, vale a definição, que é a que o `process` executa.
 */
export function currentTimer(node: GraphNode): GraphNode {
  const { timerMode, duration, until, ...data } = node.data;
  const legacy = { timerMode, duration, until };
  const upToDate = Object.values(legacy).every((value) => value === undefined);
  if (kindOf(node) !== 'timer' || upToDate) {
    return node;
  }
  if (hasEventDefinitions(data)) {
    return { ...node, data };
  }
  const eventDefinitions = [legacyDefinition(node.id, legacy)];
  return { ...node, data: { ...data, eventDefinitions } };
}
