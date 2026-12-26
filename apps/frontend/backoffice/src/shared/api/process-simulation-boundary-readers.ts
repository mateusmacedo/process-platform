import {
  isCount,
  isFilledText,
  isRecord,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import type {
  BoundaryClock,
  BoundaryTimerArmedEffect,
  BoundaryTimerCarriedEffect,
  BoundaryTrailEffect,
  BoundaryTriggeredEffect,
  OpenBoundaryTimer,
} from './process-simulation-boundary-contract';
import { nameOf, textOrNull, textsOf } from './process-simulation-values';

function occurrenceOf(value: unknown): number | null {
  return isCount(value) && value > 0 ? value : null;
}

function clockOf(value: UnknownRecord): BoundaryClock {
  return {
    timeDate: textOrNull(value.timeDate),
    timeDuration: textOrNull(value.timeDuration),
    timeCycle: textOrNull(value.timeCycle),
    occurrence: occurrenceOf(value.occurrence),
  };
}

export function toOpenBoundaryTimer(value: unknown): OpenBoundaryTimer | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: nameOf(value, value.id),
    interrupting: value.interrupting === true,
    ...clockOf(value),
  };
}

function toTimerArmed(value: UnknownRecord): BoundaryTimerArmedEffect | null {
  const { step, token, exception } = value;
  if (!isFilledText(step) || !isFilledText(token) || !isFilledText(exception)) {
    return null;
  }
  return {
    type: 'boundary-timer-armed',
    step,
    token,
    exception,
    exceptionName: textOrNull(value.exceptionName) ?? exception,
    ...clockOf(value),
  };
}

function toTimerCarried(
  value: UnknownRecord,
): BoundaryTimerCarriedEffect | null {
  const { step, token, exception } = value;
  if (!isFilledText(step) || !isFilledText(token) || !isFilledText(exception)) {
    return null;
  }
  return { type: 'boundary-timer-carried', step, token, exception };
}

function toTriggered(value: UnknownRecord): BoundaryTriggeredEffect | null {
  const { step, exception, cancelledItems } = value;
  if (!isFilledText(step) || !isFilledText(exception)) {
    return null;
  }
  return {
    type: 'boundary-triggered',
    step,
    name: nameOf(value, step),
    exception,
    exceptionName: textOrNull(value.exceptionName) ?? exception,
    interrupting: value.interrupting === true,
    cancelledActivities: textsOf(value.cancelledActivities),
    cancelledItems: isCount(cancelledItems) ? cancelledItems : 0,
    occurrence: occurrenceOf(value.occurrence),
  };
}

type BoundaryEffectReader = (
  value: UnknownRecord,
) => BoundaryTrailEffect | null;

export const BOUNDARY_EFFECT_READERS: Readonly<
  Record<string, BoundaryEffectReader>
> = {
  'boundary-timer-armed': toTimerArmed,
  'boundary-timer-carried': toTimerCarried,
  'boundary-triggered': toTriggered,
};
