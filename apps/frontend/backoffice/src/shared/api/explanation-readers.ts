import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  knownOption,
  optionalText,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import {
  type ExplanationAction,
  type ExplanationCandidate,
  type ExplanationDatum,
  type ExplanationExit,
  type ExplanationLimitation,
  type ExplanationLinkedRun,
  type ExplanationReference,
  type ExplanationRule,
  type ExplanationStatement,
  type ExplanationUnreadable,
  type ExplanationWaiting,
  LINKED_RUN_KINDS,
  type PathExplanation,
  REFERENCE_KINDS,
  RULE_MODES,
  STATEMENT_KINDS,
  UNREADABLE_SOURCES,
} from './explanation-contract';

function toReference(value: unknown): ExplanationReference | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: REFERENCE_KINDS });
  return kind === undefined ? null : { kind, id: value.id };
}

function toExit(value: unknown): ExplanationExit | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: optionalText(value.name) ?? value.id,
    condition: optionalText(value.condition) ?? null,
    isDefault: value.isDefault === true,
  };
}

function toRule(value: unknown): ExplanationRule | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  const mode = knownOption({ value: value.mode, options: RULE_MODES });
  const exits = listOf(value.exits ?? [], toExit);
  return mode === undefined || exits === null ? undefined : { mode, exits };
}

function toDatum(value: unknown): ExplanationDatum | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.step) ||
    !isFilledText(value.key)
  ) {
    return null;
  }
  return {
    step: value.step,
    key: value.key,
    label: optionalText(value.label),
    value: value.value,
    lastRecord: value.lastRecord === true,
  };
}

function toCandidate(value: unknown): ExplanationCandidate | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.kind) ||
    !isFilledText(value.id)
  ) {
    return null;
  }
  return { kind: value.kind, id: value.id };
}

function toWaiting(value: unknown): ExplanationWaiting | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  return {
    taskId: optionalText(value.taskId),
    eligible: typeof value.eligible === 'boolean' ? value.eligible : undefined,
    candidates: listOf(value.candidates ?? [], toCandidate) ?? [],
    claimedBy: optionalText(value.claimedBy),
  };
}

function toStatement(value: unknown): ExplanationStatement | null {
  if (!isRecord(value)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: STATEMENT_KINDS });
  const references = listOf(value.references, toReference);
  const data = listOf(value.data ?? [], toDatum);
  const takenExits = listOf(value.takenExits ?? [], (exit) =>
    isFilledText(exit) ? exit : null,
  );
  if (!kind || !references || !data || !takenExits) {
    return null;
  }
  return {
    kind,
    step: optionalText(value.step),
    stepName: optionalText(value.stepName),
    rule: toRule(value.rule),
    data,
    takenExits,
    note: optionalText(value.note),
    card: isRecord(value.card)
      ? {
          columnId: optionalText(value.card.columnId),
          typeId: optionalText(value.card.typeId),
        }
      : undefined,
    waiting: toWaiting(value.waiting),
    closingCause: optionalText(value.closingCause),
    references,
  };
}

function toLimitation(value: unknown): ExplanationLimitation | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.code) ||
    !isFilledText(value.text)
  ) {
    return null;
  }
  return {
    code: value.code,
    text: value.text,
    step: optionalText(value.step),
    reference: toReference(value.reference) ?? undefined,
    source: knownOption({ value: value.source, options: UNREADABLE_SOURCES }),
  };
}

function toLinkedRun(value: unknown): ExplanationLinkedRun | null {
  if (!isRecord(value) || !isFilledText(value.runId)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: LINKED_RUN_KINDS });
  return kind === undefined
    ? null
    : { kind, runId: value.runId, step: optionalText(value.step) };
}

function toUnreadable(value: unknown): ExplanationUnreadable | null {
  if (!isRecord(value)) {
    return null;
  }
  const source = knownOption({
    value: value.source,
    options: UNREADABLE_SOURCES,
  });
  return source === undefined
    ? null
    : { source, permission: optionalText(value.permission) };
}

function toAction(value: unknown): ExplanationAction | null {
  if (!isRecord(value)) {
    return null;
  }
  const { kind, taskId, processId, stepId, runId } = value;
  if (kind === 'openTask' && isFilledText(taskId)) {
    return { kind, taskId };
  }
  if (
    kind === 'proposeAdjustment' &&
    isFilledText(processId) &&
    isFilledText(stepId)
  ) {
    return { kind, processId, stepId };
  }
  if (kind === 'explainRun' && isFilledText(runId)) {
    return { kind, runId };
  }
  return null;
}

export function toPathExplanation(body: unknown): PathExplanation | null {
  if (
    !isRecord(body) ||
    !isFilledText(body.cardId) ||
    !isFilledText(body.generatedAt)
  ) {
    return null;
  }
  const statements = listOf(body.statements, toStatement);
  const limitations = listOf(body.limitations, toLimitation);
  const linkedRuns = listOf(body.linkedRuns, toLinkedRun);
  const unreadable = listOf(body.unreadable, toUnreadable);
  const actions = listOf(body.actions, toAction);
  if (!statements || !limitations || !linkedRuns || !unreadable || !actions) {
    return null;
  }
  return {
    cardId: body.cardId,
    runId: optionalText(body.runId),
    processId: optionalText(body.processId),
    processVersion: isPositiveInteger(body.processVersion)
      ? body.processVersion
      : undefined,
    generatedAt: body.generatedAt,
    statements,
    limitations,
    linkedRuns,
    unreadable,
    actions,
  };
}
