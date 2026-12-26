import {
  isCount,
  isFilledText,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import { BOUNDARY_EFFECT_READERS } from './process-simulation-boundary-readers';
import type {
  CycleStoppedEffect,
  DecisionLeftToPersonEffect,
  DecisionTakenEffect,
  ExceptionRaisedEffect,
  FilledEntry,
  LoopPassedEffect,
  MilestoneReachedEffect,
  NodeProblemEffect,
  PathEndedEffect,
  ProcessFinishedEffect,
  ResolvedBy,
  SimulationEffect,
  StepOpenedEffect,
  StepResolvedEffect,
  StepWaiting,
  SubprocessEnteredEffect,
  SubprocessFinishedEffect,
  TakenExit,
} from './process-simulation-contract';
import { ERROR_EFFECT_READERS } from './process-simulation-error-readers';
import { EVENT_EFFECT_READERS } from './process-simulation-event-readers';
import { FLOW_EFFECT_READERS } from './process-simulation-flow-readers';
import { REPETITION_EFFECT_READERS } from './process-simulation-repetition-readers';
import { START_EFFECT_READERS } from './process-simulation-start-readers';
import {
  nameOf,
  recordOrEmpty,
  textOrNull,
  toOutcome,
} from './process-simulation-values';

export const WAITINGS: readonly StepWaiting[] = [
  'person',
  'activity',
  'message',
  'time',
];
const RESOLVERS: readonly ResolvedBy[] = [
  'person',
  'activity',
  'deadline',
  'message',
  'signal',
  'engine',
];

function toTakenExit(value: unknown): TakenExit | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: nameOf(value, value.id),
    condition: textOrNull(value.condition),
  };
}

function toEntry(value: unknown): FilledEntry | null {
  if (!isRecord(value)) {
    return null;
  }
  const { label, text } = value;
  return typeof label === 'string' && typeof text === 'string'
    ? { label, text }
    : null;
}

function toStepOpened(value: UnknownRecord): StepOpenedEffect | null {
  const { step, token, kind } = value;
  const waiting = knownOption({ value: value.waiting, options: WAITINGS });
  if (
    !isFilledText(step) ||
    !isFilledText(token) ||
    !isFilledText(kind) ||
    waiting === undefined
  ) {
    return null;
  }
  return {
    type: 'step-opened',
    step,
    token,
    kind,
    name: nameOf(value, step),
    waiting,
  };
}

function toStepResolved(value: UnknownRecord): StepResolvedEffect | null {
  const { step } = value;
  const by = knownOption({ value: value.by, options: RESOLVERS });
  const exits = listOf(value.exits ?? [], toTakenExit);
  const entries = listOf(value.entries ?? [], toEntry);
  if (
    !isFilledText(step) ||
    by === undefined ||
    exits === null ||
    entries === null
  ) {
    return null;
  }
  return {
    type: 'step-resolved',
    step,
    name: nameOf(value, step),
    by,
    exits,
    entries,
    note: textOrNull(value.note),
  };
}

function toDecisionTaken(value: UnknownRecord): DecisionTakenEffect | null {
  const { step } = value;
  const exits = listOf(value.exits ?? [], toTakenExit);
  if (!isFilledText(step) || exits === null) {
    return null;
  }
  return {
    type: 'decision-taken',
    step,
    name: nameOf(value, step),
    exits,
    byDefault: value.byDefault === true,
  };
}

function toDecisionLeft(
  value: UnknownRecord,
): DecisionLeftToPersonEffect | null {
  const { step, reason } = value;
  if (!isFilledText(step) || !isFilledText(reason)) {
    return null;
  }
  return {
    type: 'decision-left-to-person',
    step,
    name: nameOf(value, step),
    reason,
  };
}

function toExceptionRaised(value: UnknownRecord): ExceptionRaisedEffect | null {
  const { step, exception } = value;
  if (!isFilledText(step) || !isFilledText(exception)) {
    return null;
  }
  return {
    type: 'exception-raised',
    step,
    name: nameOf(value, step),
    exception,
    exceptionName: isFilledText(value.exceptionName)
      ? value.exceptionName
      : exception,
    interrupting: value.interrupting === true,
    byPerson: value.origin === 'person',
    note: textOrNull(value.note),
  };
}

function toSubprocessEntered(
  value: UnknownRecord,
): SubprocessEnteredEffect | null {
  const { step } = value;
  if (!isFilledText(step)) {
    return null;
  }
  return {
    type: 'subprocess-entered',
    step,
    name: nameOf(value, step),
    inputs: recordOrEmpty(value.inputs),
  };
}

function toSubprocessFinished(
  value: UnknownRecord,
): SubprocessFinishedEffect | null {
  const { step } = value;
  if (!isFilledText(step)) {
    return null;
  }
  return {
    type: 'subprocess-finished',
    step,
    name: nameOf(value, step),
    outputs: recordOrEmpty(value.outputs),
  };
}

function toMilestone(value: UnknownRecord): MilestoneReachedEffect | null {
  const { step, milestone } = value;
  if (!isFilledText(step) || !isFilledText(milestone)) {
    return null;
  }
  return {
    type: 'milestone-reached',
    step,
    name: nameOf(value, step),
    milestone,
  };
}

function toLoopPassed(value: UnknownRecord): LoopPassedEffect | null {
  const { step, pass, maxPasses } = value;
  if (!isFilledText(step) || !isCount(pass) || !isCount(maxPasses)) {
    return null;
  }
  return {
    type: 'loop-passed',
    step,
    name: nameOf(value, step),
    pass,
    maxPasses,
    exhausted: value.exhausted === true,
  };
}

function toCycleStopped(value: UnknownRecord): CycleStoppedEffect | null {
  const { step, maxPasses } = value;
  if (!isFilledText(step) || !isCount(maxPasses)) {
    return null;
  }
  return { type: 'cycle-stopped', step, name: nameOf(value, step), maxPasses };
}

function toPathEnded(value: UnknownRecord): PathEndedEffect | null {
  const { step } = value;
  const outcome = toOutcome(value.outcome);
  if (!isFilledText(step) || outcome === null) {
    return null;
  }
  return { type: 'path-ended', step, name: nameOf(value, step), outcome };
}

function toProcessFinished(value: UnknownRecord): ProcessFinishedEffect | null {
  const outcome = toOutcome(value.outcome);
  return outcome === null ? null : { type: 'process-finished', outcome };
}

function toNodeProblem(value: UnknownRecord): NodeProblemEffect | null {
  const { step, code, message } = value;
  if (!isFilledText(step) || !isFilledText(code) || !isFilledText(message)) {
    return null;
  }
  return {
    type: 'node-problem',
    step,
    name: nameOf(value, step),
    code,
    message,
  };
}

type EffectReader = (value: UnknownRecord) => SimulationEffect | null;

const EFFECT_READERS: Readonly<Record<string, EffectReader>> = {
  'step-opened': toStepOpened,
  'step-resolved': toStepResolved,
  'decision-taken': toDecisionTaken,
  'decision-left-to-person': toDecisionLeft,
  'exception-raised': toExceptionRaised,
  'subprocess-entered': toSubprocessEntered,
  'subprocess-finished': toSubprocessFinished,
  'milestone-reached': toMilestone,
  'loop-passed': toLoopPassed,
  'cycle-stopped': toCycleStopped,
  'path-ended': toPathEnded,
  'process-finished': toProcessFinished,
  'node-problem': toNodeProblem,
  ...BOUNDARY_EFFECT_READERS,
  ...ERROR_EFFECT_READERS,
  ...EVENT_EFFECT_READERS,
  ...FLOW_EFFECT_READERS,
  ...REPETITION_EFFECT_READERS,
  ...START_EFFECT_READERS,
};

/**
 * A trilha em ordem. Um efeito de tipo que o painel não conhece fica de fora, para um tipo novo do serviço não derrubar
 * a simulação; um efeito conhecido fora do formato recusa a resposta inteira.
 */
export function toTrail(value: unknown): readonly SimulationEffect[] | null {
  if (!Array.isArray(value)) {
    return null;
  }
  const trail: SimulationEffect[] = [];
  for (const item of value) {
    if (!isRecord(item)) {
      return null;
    }
    const type = String(item.type);
    if (!Object.hasOwn(EFFECT_READERS, type)) {
      continue;
    }
    const effect = EFFECT_READERS[type](item);
    if (effect === null) {
      return null;
    }
    trail.push(effect);
  }
  return trail;
}
