import { planMilestones } from '@/shared/process/plan';

import type { BoardLane, BoardMilestoneLane, BoardStartBinding } from './board';

/** Marcos que a versão vinculada tem, na ordem do roteiro. */
export function bindingMilestones(
  binding: Pick<BoardStartBinding, 'process'>,
): readonly string[] {
  return planMilestones(binding.process.plan);
}

export interface MilestoneLaneIdParams {
  readonly binding: Pick<BoardStartBinding, 'milestones'>;
  readonly milestone: string;
}

/** Coluna que o vínculo liga ao marco; `undefined` quando o marco não move o card. */
export function milestoneLaneId(
  params: MilestoneLaneIdParams,
): string | undefined {
  const { binding, milestone } = params;
  const found = binding.milestones?.find(
    (item) => item.milestone === milestone,
  );
  return found?.laneId;
}

export interface CleanMilestonesParams {
  readonly lanes: readonly BoardLane[];
  readonly binding: BoardStartBinding;
}

/**
 * Marcos do vínculo que valem, na ordem do roteiro: o marco existe na versão vinculada e a coluna existe no quadro.
 * Sem nenhum, `undefined`, para o vínculo ficar sem o campo.
 */
export function cleanMilestones(
  params: CleanMilestonesParams,
): readonly BoardMilestoneLane[] | undefined {
  const { lanes, binding } = params;
  const laneIds = new Set(lanes.map((lane) => lane.id));
  const clean: BoardMilestoneLane[] = [];
  for (const milestone of bindingMilestones(binding)) {
    const laneId = milestoneLaneId({ binding, milestone });
    if (laneId !== undefined && laneIds.has(laneId)) {
      clean.push({ milestone, laneId });
    }
  }
  return clean.length > 0 ? clean : undefined;
}

/** Diz se as duas listas ligam os mesmos marcos às mesmas colunas, na mesma ordem. */
export function sameMilestones(
  a: readonly BoardMilestoneLane[] | undefined,
  b: readonly BoardMilestoneLane[] | undefined,
): boolean {
  const first = a ?? [];
  const second = b ?? [];
  if (first.length !== second.length) {
    return false;
  }
  return first.every((item, index) => {
    const other = second[index];
    return item.milestone === other?.milestone && item.laneId === other.laneId;
  });
}

export interface WithMilestoneLaneParams {
  readonly binding: BoardStartBinding;
  readonly milestone: string;
  /** Coluna de destino; vazia, o marco deixa de mover o card. */
  readonly laneId: string;
}

/** O vínculo com o marco ligado à coluna, no lugar da ligação que ele tinha. */
export function withMilestoneLane(
  params: WithMilestoneLaneParams,
): BoardStartBinding {
  const { binding, milestone, laneId } = params;
  const others = (binding.milestones ?? []).filter(
    (item) => item.milestone !== milestone,
  );
  const milestones =
    laneId === '' ? others : [...others, { milestone, laneId }];
  return {
    ...binding,
    milestones: milestones.length > 0 ? milestones : undefined,
  };
}
