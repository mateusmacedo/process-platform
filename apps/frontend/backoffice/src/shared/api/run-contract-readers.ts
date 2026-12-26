import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  isTimestamp,
  knownOption,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import type { Page } from './board-contract';
import { toPage } from './board-contract-readers';
import { toCollectionItem } from './collection-item-contract';
import { type RunBoundary, toRunBoundary } from './run-boundaries-contract';
import {
  type ActivationWaiting,
  type ClosingCause,
  type OutcomeKind,
  type PendingKind,
  RUN_LIFECYCLES,
  type RunActivation,
  type RunClosing,
  type RunData,
  type RunLifecycle,
  type RunOutcome,
  type RunPending,
  type RunTermination,
  type RunTrigger,
  type SignalReceipt,
  type TimelineEntry,
} from './run-contract';
import {
  type RunCorrelationKey,
  toCorrelationKey,
} from './run-correlation-contract';
import { toRunProcessData } from './run-data-contract';
import {
  type RunMessageSubscription,
  toMessageSubscription,
} from './run-messages-contract';
import {
  type RunSignalSubscription,
  toSignalSubscription,
} from './run-signals-contract';
import { toRunStart } from './run-start-contract';
import { toRunStepStates } from './run-steps-contract';
import { toStepInstance } from './step-instance-contract';

const WAITINGS: readonly ActivationWaiting[] = [
  'person',
  'milestone',
  'time',
  'signal',
  'message',
  'incident',
  'child',
  'activity',
];

const TRIGGERS: readonly RunTrigger[] = [
  'column',
  'manual',
  'automation',
  'event',
];

const PENDING_KINDS: readonly PendingKind[] = ['cancel', 'pause', 'resume'];

const CLOSING_CAUSES: readonly ClosingCause[] = [
  'completed',
  'cancelled',
  'failed',
  'migrated',
];

const OUTCOME_KINDS: readonly OutcomeKind[] = [
  'completed',
  'rejected',
  'cancelled',
  'expired',
  'other',
];

function textOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

function textOrEmpty(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function toActivation(value: unknown): RunActivation | null {
  if (!isRecord(value) || !isFilledText(value.step)) {
    return null;
  }
  const waiting = knownOption({ value: value.waiting, options: WAITINGS });
  const boundaries = listOf(value.boundaries ?? [], toRunBoundary);
  if (waiting === undefined || boundaries === null) {
    return null;
  }
  return {
    activationId: textOrEmpty(value.activationId),
    taskId: textOrNull(value.taskId),
    step: value.step,
    stepName: isFilledText(value.stepName) ? value.stepName : value.step,
    waiting,
    milestone: textOrNull(value.milestone),
    dueAt: isTimestamp(value.dueAt) ? value.dueAt : undefined,
    eventName: optionalText(value.eventName),
    item: toCollectionItem(value.item) ?? undefined,
    incidentId: optionalText(value.incidentId),
    childRunId: optionalText(value.childRunId),
    activityTitle: optionalText(value.activityTitle),
    compensationOf: optionalText(value.compensationOf),
    adHoc: value.adHoc === true ? true : undefined,
    boundaries,
    repetition: toStepInstance(value.repetition),
  };
}

function toPending(value: unknown): RunPending | null {
  if (!isRecord(value)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: PENDING_KINDS });
  if (kind === undefined) {
    return null;
  }
  return {
    kind,
    requestedBy: textOrEmpty(value.requestedBy),
    reason: textOrNull(value.reason),
    requestedAt: textOrEmpty(value.requestedAt),
  };
}

function toOutcome(value: unknown): RunOutcome | null {
  if (!isRecord(value)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: OUTCOME_KINDS });
  if (kind === undefined) {
    return null;
  }
  return { kind, label: textOrEmpty(value.label) };
}

function toTermination(value: unknown): RunTermination | undefined {
  if (!isRecord(value) || !isFilledText(value.step)) {
    return undefined;
  }
  return { step: value.step, name: textOrEmpty(value.name) || value.step };
}

function toClosing(value: unknown): RunClosing | null {
  if (!isRecord(value)) {
    return null;
  }
  const cause = knownOption({ value: value.cause, options: CLOSING_CAUSES });
  if (cause === undefined) {
    return null;
  }
  return {
    cause,
    outcome: toOutcome(value.outcome),
    reason: textOrNull(value.reason),
    closedAt: textOrEmpty(value.closedAt),
    termination: toTermination(value.termination),
  };
}

interface RunIdentity {
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
}

function identityOf(value: UnknownRecord): RunIdentity | null {
  const { runId, cardId, boardId, processId, processVersion } = value;
  if (
    !isFilledText(runId) ||
    !isFilledText(cardId) ||
    !isFilledText(boardId) ||
    !isFilledText(processId) ||
    !isPositiveInteger(processVersion)
  ) {
    return null;
  }
  return { runId, cardId, boardId, processId, processVersion };
}

interface RunState {
  readonly lifecycle: RunLifecycle;
  readonly trigger: RunTrigger;
  readonly activations: readonly RunActivation[];
  readonly blockBoundaries: readonly RunBoundary[];
  readonly signalSubscriptions: readonly RunSignalSubscription[];
  readonly messageSubscriptions: readonly RunMessageSubscription[];
  readonly correlationKeys: readonly RunCorrelationKey[];
  readonly milestones: readonly string[];
}

function stateOf(value: UnknownRecord): RunState | null {
  const lifecycle = knownOption({
    value: value.lifecycle,
    options: RUN_LIFECYCLES,
  });
  const trigger = knownOption({ value: value.trigger, options: TRIGGERS });
  const activations = listOf(value.activations ?? [], toActivation);
  const blockBoundaries = listOf(value.blockBoundaries ?? [], toRunBoundary);
  const signalSubscriptions = listOf(
    value.signalSubscriptions ?? [],
    toSignalSubscription,
  );
  const messageSubscriptions = listOf(
    value.messageSubscriptions ?? [],
    toMessageSubscription,
  );
  const correlationKeys = listOf(value.correlationKeys ?? [], toCorrelationKey);
  const milestones = listOf(value.milestones ?? [], textOrNull);
  if (
    lifecycle === undefined ||
    trigger === undefined ||
    activations === null ||
    blockBoundaries === null ||
    signalSubscriptions === null ||
    messageSubscriptions === null ||
    correlationKeys === null ||
    milestones === null
  ) {
    return null;
  }
  return {
    lifecycle,
    trigger,
    activations,
    blockBoundaries,
    signalSubscriptions,
    messageSubscriptions,
    correlationKeys,
    milestones,
  };
}

/** Lê o recibo do sinal; `null` quando ele sai do formato. */
export function toSignalReceipt(value: unknown): SignalReceipt | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.activationId) ||
    !isFilledText(value.eventName)
  ) {
    return null;
  }
  return {
    activationId: value.activationId,
    eventName: value.eventName,
    receivedAt: textOrEmpty(value.receivedAt),
  };
}

/** Lê uma execução do contrato do `run`; `null` quando ela sai do formato. */
export function toRun(value: unknown): RunData | null {
  if (!isRecord(value)) {
    return null;
  }
  const identity = identityOf(value);
  const state = stateOf(value);
  const start = toRunStart(value.start);
  if (identity === null || state === null) {
    return null;
  }
  return {
    ...identity,
    ...state,
    ...(start !== undefined && { start }),
    processName: textOrNull(value.processName),
    bindingKey: textOrEmpty(value.bindingKey),
    bindingVersion: isPositiveInteger(value.bindingVersion)
      ? value.bindingVersion
      : 0,
    startedBy: textOrEmpty(value.startedBy),
    startedAt: textOrEmpty(value.startedAt),
    stepStates: toRunStepStates(value.stepStates),
    data: toRunProcessData(value.data),
    pending: toPending(value.pending),
    closing: toClosing(value.closing),
    parentRunId: textOrNull(value.parentRunId),
    parentActivationId: textOrNull(value.parentActivationId),
    migratedFrom: textOrNull(value.migratedFrom),
    migratedTo: textOrNull(value.migratedTo),
  };
}

/** Lê uma página de execuções; `null` quando alguma sai do formato. */
export function toRunPage(value: unknown): Page<RunData> | null {
  return toPage({ value, read: toRun });
}

function toTimelineEntry(value: unknown): TimelineEntry | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.eventId) ||
    !isFilledText(value.type)
  ) {
    return null;
  }
  return {
    eventId: value.eventId,
    type: value.type,
    occurredAt: textOrEmpty(value.occurredAt),
    actor: textOrEmpty(value.actor),
    body: isRecord(value.body) ? value.body : {},
  };
}

/** Lê uma página da linha do tempo, do fato mais recente ao mais antigo; `null` quando algum sai do formato. */
export function toTimelinePage(value: unknown): Page<TimelineEntry> | null {
  return toPage({ value, read: toTimelineEntry });
}
