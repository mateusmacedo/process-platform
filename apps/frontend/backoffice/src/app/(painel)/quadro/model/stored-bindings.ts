import { isRecord, keepValid } from '@/shared/process/stored-values';

import type { BoardMilestoneLane, BoardStartBinding } from './board';
import { toProcesses } from './stored-process';

function toText(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

function toMilestoneLane(value: unknown): BoardMilestoneLane | null {
  if (
    !isRecord(value) ||
    typeof value.milestone !== 'string' ||
    typeof value.laneId !== 'string'
  ) {
    return null;
  }
  return { milestone: value.milestone, laneId: value.laneId };
}

/** Início automático gravado no quadro; `null` quando falta o id, a coluna ou um roteiro legível. */
export function toStartBinding(value: unknown): BoardStartBinding | null {
  if (
    !isRecord(value) ||
    typeof value.id !== 'string' ||
    typeof value.laneId !== 'string'
  ) {
    return null;
  }
  const process = toProcesses([value.process])?.[0];
  if (process === undefined) {
    return null;
  }
  return {
    id: value.id,
    laneId: value.laneId,
    typeKey: typeof value.typeKey === 'string' ? value.typeKey : undefined,
    process,
    milestones: keepValid({ value: value.milestones, parse: toMilestoneLane }),
    guardedLaneIds: keepValid({ value: value.guardedLaneIds, parse: toText }),
  };
}
