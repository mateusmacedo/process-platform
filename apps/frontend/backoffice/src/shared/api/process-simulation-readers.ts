import type { StepState } from '@/shared/process/engine-states';
import {
  type FieldValues,
  parseFields,
  type StepField,
} from '@/shared/process/fields';
import {
  isCount,
  isFilledText,
  isRecord,
  knownOption,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import type {
  OpenChoice,
  OpenException,
  OpenResolution,
  OpenState,
  OpenStep,
  OpenTimes,
  SimulationDuration,
  SimulationIssue,
  SimulationResult,
  SimulationStatus,
} from './process-simulation-contract';
import { toTrail, WAITINGS } from './process-simulation-trail-readers';
import {
  nameOf,
  recordOrEmpty,
  textOrNull,
  toOutcome,
} from './process-simulation-values';

const STATUSES: readonly SimulationStatus[] = [
  'not-started',
  'running',
  'completed',
];
const OPEN_STATES: readonly OpenState[] = ['pending', 'waiting', 'scope'];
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
  };
}

/** Os valores iniciais dos campos como a tela os preenche: texto ou marca; um número vira o texto dele. */
function toInitialValues(value: unknown): FieldValues {
  const values: Record<string, string | boolean> = {};
  for (const [id, initial] of Object.entries(recordOrEmpty(value))) {
    if (typeof initial === 'string' || typeof initial === 'boolean') {
      values[id] = initial;
    } else if (typeof initial === 'number') {
      values[id] = String(initial);
    }
  }
  return values;
}

function fieldsOf(value: unknown): readonly StepField[] {
  return parseFields(value ?? []) ?? [];
}

function toOpenStep(value: unknown): OpenStep | null {
  if (!isRecord(value)) {
    return null;
  }
  const { token, step, kind } = value;
  const state = knownOption({ value: value.state, options: OPEN_STATES });
  const choices = listOf(value.choices ?? [], toChoice);
  const exceptions = listOf(value.exceptions ?? [], toOpenException);
  if (
    !isFilledText(token) ||
    !isFilledText(step) ||
    !isFilledText(kind) ||
    state === undefined ||
    choices === null ||
    exceptions === null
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
    fields: fieldsOf(value.fields),
    initialValues: toInitialValues(value.initialValues),
    times: toTimes(value.times),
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
  if (
    status === undefined ||
    !isCount(value.applied) ||
    trail === null ||
    open === null ||
    taken === null ||
    issues === null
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
    issues,
  };
}
