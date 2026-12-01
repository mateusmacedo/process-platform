import type { BoardLane, BoardStartBinding } from './board';

export interface CleanGuardsParams {
  readonly lanes: readonly BoardLane[];
  readonly binding: BoardStartBinding;
}

/**
 * Colunas protegidas que valem, na ordem do quadro: a coluna existe e não é a de entrada do vínculo, onde é a pessoa
 * que põe o card. Sem nenhuma, `undefined`, para o vínculo ficar sem o campo.
 */
export function cleanGuards(
  params: CleanGuardsParams,
): readonly string[] | undefined {
  const { lanes, binding } = params;
  const wanted = new Set(binding.guardedLaneIds);
  const clean: string[] = [];
  for (const lane of lanes) {
    if (wanted.has(lane.id) && lane.id !== binding.laneId) {
      clean.push(lane.id);
    }
  }
  return clean.length > 0 ? clean : undefined;
}

/** Diz se as duas listas protegem as mesmas colunas, na mesma ordem. */
export function sameGuards(
  a: readonly string[] | undefined,
  b: readonly string[] | undefined,
): boolean {
  const first = a ?? [];
  const second = b ?? [];
  return (
    first.length === second.length &&
    first.every((laneId, index) => laneId === second[index])
  );
}

export interface WithGuardedLaneParams {
  readonly binding: BoardStartBinding;
  readonly laneId: string;
  readonly guarded: boolean;
}

/** O vínculo com a coluna protegida ou liberada. */
export function withGuardedLane(
  params: WithGuardedLaneParams,
): BoardStartBinding {
  const { binding, laneId, guarded } = params;
  const others = (binding.guardedLaneIds ?? []).filter(
    (candidate) => candidate !== laneId,
  );
  const guardedLaneIds = guarded ? [...others, laneId] : others;
  return {
    ...binding,
    guardedLaneIds: guardedLaneIds.length > 0 ? guardedLaneIds : undefined,
  };
}
