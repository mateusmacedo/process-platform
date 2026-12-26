import { isStartEventKind } from '@/shared/process/start-text';
import {
  isFilledText,
  isRecord,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import type {
  EventRaceDecidedEffect,
  LostWait,
  ProcessStartedEffect,
  StartTrailEffect,
} from './process-simulation-start-contract';
import { nameOf } from './process-simulation-values';

/** NOTE: o gatilho que o painel não conhece fica de fora, e a trilha segue dizendo por qual Início o processo começou. */
function toProcessStarted(value: UnknownRecord): ProcessStartedEffect {
  const { step, trigger } = value;
  if (!isFilledText(step)) {
    return { type: 'process-started' };
  }
  const eventName = optionalText(value.eventName);
  const event = isStartEventKind(trigger)
    ? { kind: trigger, ...(eventName !== undefined && { eventName }) }
    : undefined;
  return {
    type: 'process-started',
    at: {
      step,
      name: nameOf(value, step),
      ...(event !== undefined && { event }),
    },
  };
}

function toLostWait(value: unknown): LostWait | null {
  return isRecord(value) && isFilledText(value.step)
    ? { step: value.step, name: nameOf(value, value.step) }
    : null;
}

function toEventRaceDecided(
  value: UnknownRecord,
): EventRaceDecidedEffect | null {
  const { step, winner, winnerName } = value;
  if (!isFilledText(step) || !isFilledText(winner)) {
    return null;
  }
  const lost = Array.isArray(value.lost) ? value.lost : [];
  return {
    type: 'event-race-decided',
    step,
    name: nameOf(value, step),
    winner,
    winnerName: isFilledText(winnerName) ? winnerName : winner,
    lost: lost.map(toLostWait).filter((wait) => wait !== null),
  };
}

type StartEffectReader = (value: UnknownRecord) => StartTrailEffect | null;

export const START_EFFECT_READERS: Readonly<Record<string, StartEffectReader>> =
  {
    'process-started': toProcessStarted,
    'event-race-decided': toEventRaceDecided,
  };
