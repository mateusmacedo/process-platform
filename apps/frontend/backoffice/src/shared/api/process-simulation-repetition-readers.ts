import { REPETITION_MODES } from '@/shared/process/step-instance';
import {
  isCount,
  isFilledText,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import type {
  RepetitionEndedEffect,
  RepetitionProblemEffect,
  RepetitionStartedEffect,
  RepetitionStoppedEffect,
  RepetitionTrailEffect,
} from './process-simulation-repetition-contract';
import { nameOf, textOrNull } from './process-simulation-values';

function toStarted(value: UnknownRecord): RepetitionStartedEffect | null {
  const { step, instances } = value;
  const mode = knownOption({ value: value.mode, options: REPETITION_MODES });
  if (!isFilledText(step) || mode === undefined || !isCount(instances)) {
    return null;
  }
  return {
    type: 'repetition-started',
    step,
    name: nameOf(value, step),
    mode,
    instances,
  };
}

function toEnded(value: UnknownRecord): RepetitionEndedEffect | null {
  const { step, created, completed, terminated } = value;
  if (
    !isFilledText(step) ||
    !isCount(created) ||
    !isCount(completed) ||
    !isCount(terminated)
  ) {
    return null;
  }
  return {
    type: 'repetition-ended',
    step,
    name: nameOf(value, step),
    created,
    completed,
    terminated,
    ending: textOrNull(value.ending) ?? '',
  };
}

function toProblem(value: UnknownRecord): RepetitionProblemEffect | null {
  const { step } = value;
  if (!isFilledText(step)) {
    return null;
  }
  return {
    type: 'repetition-problem',
    step,
    name: nameOf(value, step),
    message: textOrNull(value.message) ?? '',
  };
}

function toStopped(value: UnknownRecord): RepetitionStoppedEffect | null {
  const { step } = value;
  if (!isFilledText(step)) {
    return null;
  }
  return {
    type: 'repetition-stopped',
    step,
    name: nameOf(value, step),
    message: textOrNull(value.message) ?? '',
  };
}

type RepetitionEffectReader = (
  value: UnknownRecord,
) => RepetitionTrailEffect | null;

/** Os leitores dos efeitos da etapa que se repete, pelo tipo. */
export const REPETITION_EFFECT_READERS: Readonly<
  Record<string, RepetitionEffectReader>
> = {
  'repetition-started': toStarted,
  'repetition-ended': toEnded,
  'repetition-problem': toProblem,
  'repetition-stopped': toStopped,
};
