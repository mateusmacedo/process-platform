/**
 * A Decisão por evento: espera vários eventos ao mesmo tempo e segue pelo primeiro que ocorrer. Quem espera é o bloco
 * de destino de cada ligação, e por isso ela só leva a blocos que esperam um evento.
 */

import { kindOf } from './block-specs';
import type { BlockKind, Graph } from './blocks';

const EVENT_TARGETS: ReadonlySet<BlockKind> = new Set([
  'wait-event',
  'timer',
  'receive-task',
]);

export interface FollowParams {
  readonly source: BlockKind;
  readonly target: BlockKind;
}

/** O destino serve à origem: só a Decisão por evento escolhe a quem leva. */
export function canFollow({ source, target }: FollowParams): boolean {
  return source !== 'event-gateway' || EVENT_TARGETS.has(target);
}

export interface BlockPlace {
  /** O bloco de onde a ligação sai. */
  readonly sourceId?: string;
  /** O bloco a que ela chega, quando o novo entra no meio dela. */
  readonly targetId?: string;
}

export interface FitsPlaceParams extends BlockPlace {
  readonly graph: Graph;
  readonly kind: BlockKind;
}

/** O tipo cabe entre os blocos vizinhos dele, sem deixar uma Decisão por evento levar a quem não espera nada. */
export function fitsPlace(params: FitsPlaceParams): boolean {
  const { graph, kind, sourceId, targetId } = params;
  const source = graph.nodes.find((node) => node.id === sourceId);
  const target = graph.nodes.find((node) => node.id === targetId);
  return (
    (source === undefined ||
      canFollow({ source: kindOf(source), target: kind })) &&
    (target === undefined ||
      canFollow({ source: kind, target: kindOf(target) }))
  );
}
