import { parseFields } from '@/shared/process/field-parsing';
import type { StepField } from '@/shared/process/fields';
import type { StepState } from '@/shared/process/step-marks';
import {
  isCount,
  isFilledText,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import { toCollectionItem } from './collection-item-contract';
import { toFieldValues } from './field-values-contract';
import { toOpenBoundaryTimer } from './process-simulation-boundary-readers';
import type {
  LookedUpCandidate,
  LookupProblem,
  OpenChoice,
  OpenException,
  OpenResolution,
  OpenState,
  OpenStep,
  OpenTimes,
  SimulatedCandidate,
  SimulationCorrelation,
  SimulationDuration,
  SimulationIssue,
  SimulationResult,
  SimulationStatus,
} from './process-simulation-contract';
import { toFlowTimer } from './process-simulation-flow-readers';
import { toTrail, WAITINGS } from './process-simulation-trail-readers';
import {
  nameOf,
  recordOrEmpty,
  textOrNull,
  toOutcome,
} from './process-simulation-values';
import { toStepInstance } from './step-instance-contract';
import { toProgress } from './step-progress-contract';
import {
  DIRECTORY_CANDIDATE_KINDS,
  toTaskCandidate,
} from './task-candidates-contract';

const STATUSES: readonly SimulationStatus[] = [
  'not-started',
  'running',
  'completed',
];
const OPEN_STATES: readonly OpenState[] = [
  'pending',
  'waiting',
  'scope',
  'failed',
];
const RESOLUTIONS: readonly OpenResolution[] = ['complete', 'choose'];
const DIAGRAM_STATES: readonly StepState[] = ['active', 'waiting', 'done'];

function toChoice(value: unknown): OpenChoice | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return { id: value.id, name: nameOf(value, value.id) };
}

function toOpenException(value: unknown): OpenException | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: nameOf(value, value.id),
    trigger: isFilledText(value.trigger) ? value.trigger : 'error',
    interrupting: value.interrupting === true,
  };
}

function toDuration(value: unknown): SimulationDuration | null {
  if (!isRecord(value)) {
    return null;
  }
  const { amount, unit } = value;
  const valid = typeof amount === 'number' && isFilledText(unit);
  return valid ? { amount, unit } : null;
}

function toTimes(value: unknown): OpenTimes {
  const times = recordOrEmpty(value);
  return {
    dueIn: toDuration(times.dueIn),
    deadline: toDuration(times.deadline),
    duration: toDuration(times.duration),
    until: textOrNull(times.until),
    timer: toFlowTimer(times.timer),
  };
}

function fieldsOf(value: unknown): readonly StepField[] {
  return parseFields(value ?? []) ?? [];
}

const LOOKUP_PROBLEMS: readonly LookupProblem[] = [
  'expression_failed',
  'invalid_result',
  'over_limit',
];

function textItem(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

function toLookedUp(value: UnknownRecord): LookedUpCandidate | null {
  const { lookup } = value;
  const kind = knownOption({
    value: value.kind,
    options: DIRECTORY_CANDIDATE_KINDS,
  });
  const values = isRecord(lookup) ? listOf(lookup.values, textItem) : null;
  if (kind === undefined || !isRecord(lookup) || values === null) {
    return null;
  }
  const problem = knownOption({
    value: lookup.problem,
    options: LOOKUP_PROBLEMS,
  });
  return {
    kind,
    lookup: {
      values,
      sameUnitAs: textItem(lookup.sameUnitAs),
      problem: problem ?? null,
    },
  };
}

function toSimulatedCandidate(value: unknown): SimulatedCandidate | null {
  if (!isRecord(value)) {
    return null;
  }
  if (value.kind === 'card-assignee') {
    return { kind: 'card-assignee', id: null };
  }
  return value.lookup === undefined
    ? toTaskCandidate(value)
    : toLookedUp(value);
}

function toOpenStep(value: unknown): OpenStep | null {
  if (!isRecord(value)) {
    return null;
  }
  const { token, step, kind } = value;
  const state = knownOption({ value: value.state, options: OPEN_STATES });
  const choices = listOf(value.choices ?? [], toChoice);
  const exceptions = listOf(value.exceptions ?? [], toOpenException);
  const boundaryTimers = listOf(
    value.boundaryTimers ?? [],
    toOpenBoundaryTimer,
  );
  if (
    !isFilledText(token) ||
    !isFilledText(step) ||
    !isFilledText(kind) ||
    state === undefined ||
    choices === null ||
    exceptions === null ||
    boundaryTimers === null
  ) {
    return null;
  }
  return {
    token,
    step,
    kind,
    name: nameOf(value, step),
    state,
    waiting: knownOption({ value: value.waiting, options: WAITINGS }) ?? null,
    resolution:
      knownOption({ value: value.resolution, options: RESOLUTIONS }) ?? null,
    choices,
    multiple: value.multiple === true,
    exceptions,
    boundaryTimers,
    fields: fieldsOf(value.fields),
    initialValues: toFieldValues(value.initialValues),
    times: toTimes(value.times),
    item: toCollectionItem(value.item) ?? undefined,
    candidates: listOf(value.candidates, toSimulatedCandidate) ?? undefined,
    repetition: toStepInstance(value.repetition),
  };
}

function toIssue(value: unknown): SimulationIssue | null {
  if (!isRecord(value)) {
    return null;
  }
  const { code, message, answer } = value;
  if (!isFilledText(code) || !isFilledText(message)) {
    return null;
  }
  return {
    code,
    step: textOrNull(value.step),
    nodeId: textOrNull(value.nodeId),
    answer: isCount(answer) ? answer : null,
    message,
  };
}

function toCorrelation(value: unknown): SimulationCorrelation | null {
  if (!isRecord(value) || !isFilledText(value.key)) {
    return null;
  }
  const failed = listOf(value.failed ?? [], textOrNull);
  if (failed === null) {
    return null;
  }
  return {
    key: value.key,
    step: textOrNull(value.step),
    values: recordOrEmpty(value.values),
    failed,
  };
}

function toStates(value: unknown): ReadonlyMap<string, StepState> {
  const states = new Map<string, StepState>();
  for (const [step, state] of Object.entries(recordOrEmpty(value))) {
    const known = knownOption({ value: state, options: DIAGRAM_STATES });
    if (known !== undefined) {
      states.set(step, known);
    }
  }
  return states;
}

/** Lê a resposta da simulação; `null` quando ela sai do formato, o que a tela mostra como resposta inesperada. */
export function toSimulationResult(value: unknown): SimulationResult | null {
  if (!isRecord(value)) {
    return null;
  }
  const status = knownOption({ value: value.status, options: STATUSES });
  const trail = toTrail(value.trail ?? []);
  const open = listOf(value.open ?? [], toOpenStep);
  const taken = listOf(value.takenExits ?? [], textOrNull);
  const issues = listOf(value.issues ?? [], toIssue);
  const correlations = listOf(value.correlations ?? [], toCorrelation);
  if (
    status === undefined ||
    !isCount(value.applied) ||
    trail === null ||
    open === null ||
    taken === null ||
    issues === null ||
    correlations === null
  ) {
    return null;
  }
  return {
    status,
    outcome: toOutcome(value.outcome),
    applied: value.applied,
    trail,
    open,
    states: toStates(value.states),
    takenExits: new Set(taken),
    progress: toProgress(value.progress),
    issues,
    correlations,
  };
}
