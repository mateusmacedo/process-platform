import {
  isCount,
  isFilledText,
  isRecord,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import type {
  FlowTimer,
  ScopeTerminatedEffect,
} from './process-simulation-flow-contract';
import { nameOf, textOrNull, textsOf } from './process-simulation-values';

/** O tempo da etapa; sem ele, ela não espera um tempo ou o desenho o guarda no formato antigo. */
export function toFlowTimer(value: unknown): FlowTimer | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  return {
    timeDate: textOrNull(value.timeDate),
    timeDuration: textOrNull(value.timeDuration),
    timeCycle: textOrNull(value.timeCycle),
  };
}

function countOf(value: unknown): number {
  return isCount(value) ? value : 0;
}

function toScopeTerminated(value: UnknownRecord): ScopeTerminatedEffect | null {
  const { step } = value;
  if (!isFilledText(step)) {
    return null;
  }
  return {
    type: 'scope-terminated',
    scope: textOrNull(value.scope),
    step,
    name: nameOf(value, step),
    cancelledActivities: textsOf(value.cancelledActivities),
    cancelledSteps: countOf(value.cancelledSteps),
    cancelledItems: countOf(value.cancelledItems),
    droppedArrivals: countOf(value.droppedArrivals),
  };
}

type FlowEffectReader = (value: UnknownRecord) => ScopeTerminatedEffect | null;

export const FLOW_EFFECT_READERS: Readonly<Record<string, FlowEffectReader>> = {
  'scope-terminated': toScopeTerminated,
};
