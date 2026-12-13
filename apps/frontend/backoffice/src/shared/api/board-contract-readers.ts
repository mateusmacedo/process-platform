import {
  isCount,
  isFilledText,
  isRecord,
  knownOption,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import type {
  ArchivedData,
  BoardColor,
  BoardDetails,
  BoardRuleName,
  BoardSummary,
  CapacityWaitData,
  CapacityWaitState,
  CardData,
  CardTypeData,
  ChecklistItemData,
  ChildrenCount,
  ColumnData,
  LabelData,
  Page,
  WipData,
} from './board-contract';

const CAPACITY_WAIT_STATES: readonly CapacityWaitState[] = [
  'waiting',
  'expired',
];

const COLORS: ReadonlySet<string> = new Set([
  'danger',
  'warning',
  'success',
  'info',
  'primary',
  'secondary',
]);

const RULES: ReadonlySet<string> = new Set([
  'parentWaitsChildren',
  'parentFollowsChildren',
  'doneWaitsProcess',
  'processEndMovesCard',
  'doneWaitsBlockers',
  'childInherits',
]);

function isColor(value: unknown): value is BoardColor {
  return typeof value === 'string' && COLORS.has(value);
}

function isRule(value: unknown): value is BoardRuleName {
  return typeof value === 'string' && RULES.has(value);
}

interface CountOrParams {
  readonly value: unknown;
  readonly fallback: number;
}

function countOr({ value, fallback }: CountOrParams): number {
  return isCount(value) ? value : fallback;
}

function textOrNull(value: unknown): string | null {
  return optionalText(value) ?? null;
}

function recordOrNull(value: unknown): UnknownRecord | null {
  return isRecord(value) ? value : null;
}

function texts(value: unknown): string[] {
  return listOf(value, (item) => (isFilledText(item) ? item : null)) ?? [];
}

export function toLabel(value: unknown): LabelData | null {
  if (!isRecord(value) || !isFilledText(value.id) || !isColor(value.color)) {
    return null;
  }
  return {
    id: value.id,
    name: optionalText(value.name) ?? '',
    color: value.color,
  };
}

export function toCardType(value: unknown): CardTypeData | null {
  const label = toLabel(value);
  if (label === null || !isRecord(value)) {
    return null;
  }
  return {
    ...label,
    fields: recordOrNull(value.fields) ?? {},
    cardCount: countOr({ value: value.cardCount, fallback: 0 }),
    revision: countOr({ value: value.revision, fallback: 0 }),
  };
}

/** As regras que o painel conhece; uma regra nova do serviço fica de fora até a tela saber dela. */
function rulesOf(value: unknown): BoardRuleName[] {
  const rules: BoardRuleName[] = [];
  if (!Array.isArray(value)) {
    return rules;
  }
  for (const item of value) {
    if (isRule(item)) {
      rules.push(item);
    }
  }
  return rules;
}

export function toBoardSummary(value: unknown): BoardSummary | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: optionalText(value.name) ?? '',
    codePrefix: optionalText(value.codePrefix) ?? '',
    rules: rulesOf(value.rules),
    doneColumnId: textOrNull(value.doneColumnId),
    labels: listOf(value.labels ?? [], toLabel) ?? [],
    cardCount: countOr({ value: value.cardCount, fallback: 0 }),
    revision: countOr({ value: value.revision, fallback: 0 }),
  };
}

function toWip(value: unknown): WipData | null {
  if (!isRecord(value) || !isCount(value.limit)) {
    return null;
  }
  return { limit: value.limit, strict: value.strict === true };
}

export function toColumn(value: unknown): ColumnData | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: optionalText(value.name) ?? '',
    wip: toWip(value.wip),
    hidden: value.hidden === true,
    locked: value.locked === true,
    cardCount: countOr({ value: value.cardCount, fallback: 0 }),
    revision: countOr({ value: value.revision, fallback: 0 }),
  };
}

export function toBoardDetails(value: unknown): BoardDetails | null {
  const summary = toBoardSummary(value);
  if (summary === null || !isRecord(value)) {
    return null;
  }
  const columns = listOf(value.columns ?? [], toColumn);
  const cardTypes = listOf(value.cardTypes ?? [], toCardType);
  if (columns === null || cardTypes === null) {
    return null;
  }
  return { ...summary, columns, cardTypes };
}

function toChecklistItem(value: unknown): ChecklistItemData | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    text: optionalText(value.text) ?? '',
    done: value.done === true,
  };
}

function childrenOf(value: unknown): ChildrenCount {
  if (!isRecord(value)) {
    return { total: 0, done: 0 };
  }
  return {
    total: countOr({ value: value.total, fallback: 0 }),
    done: countOr({ value: value.done, fallback: 0 }),
  };
}

function archivedOf(value: unknown): ArchivedData | null {
  if (!isRecord(value) || !isFilledText(value.at)) {
    return null;
  }
  return { at: value.at, rootId: optionalText(value.rootId) ?? '' };
}

/** A espera por vaga do cartão; `null` sem ela, inclusive no cartão de antes da espera existir no contrato. */
function capacityWaitOf(value: unknown): CapacityWaitData | null {
  if (!isRecord(value)) {
    return null;
  }
  const { columnId, milestone, runId, since, deadline } = value;
  const state = knownOption({
    value: value.state,
    options: CAPACITY_WAIT_STATES,
  });
  if (
    !isFilledText(columnId) ||
    !isFilledText(milestone) ||
    !isFilledText(runId) ||
    !isFilledText(since) ||
    !isFilledText(deadline) ||
    state === undefined
  ) {
    return null;
  }
  return { columnId, milestone, runId, since, deadline, state };
}

export function toCard(value: unknown): CardData | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.id) ||
    !isFilledText(value.columnId)
  ) {
    return null;
  }
  return {
    id: value.id,
    boardId: optionalText(value.boardId) ?? '',
    columnId: value.columnId,
    number: countOr({ value: value.number, fallback: 0 }),
    code: optionalText(value.code) ?? '',
    title: optionalText(value.title) ?? '',
    description: optionalText(value.description) ?? '',
    typeId: textOrNull(value.typeId),
    fields: recordOrNull(value.fields) ?? {},
    labelIds: texts(value.labelIds),
    dueDate: textOrNull(value.dueDate),
    dueDone: value.dueDone === true,
    checklist: listOf(value.checklist ?? [], toChecklistItem) ?? [],
    assigneeId: textOrNull(value.assigneeId),
    attachmentCount: countOr({ value: value.attachmentCount, fallback: 0 }),
    parentId: textOrNull(value.parentId),
    blockedBy: texts(value.blockedBy),
    relatedCardIds: texts(value.relatedCardIds),
    children: childrenOf(value.children),
    archived: archivedOf(value.archived),
    runId: textOrNull(value.runId),
    startPending: value.startPending === true,
    delegatedTaskId: textOrNull(value.delegatedTaskId),
    capacityWait: capacityWaitOf(value.capacityWait),
    revision: countOr({ value: value.revision, fallback: 0 }),
  };
}

/** O corpo lido e como ler cada item dele. */
export interface ItemsReading<T> {
  readonly value: unknown;
  readonly read: (item: unknown) => T | null;
}

/** Lê uma página do contrato; `null` quando algum item não é lido. */
export function toPage<T>({ value, read }: ItemsReading<T>): Page<T> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items ?? [], read);
  if (items === null) {
    return null;
  }
  return { items, nextCursor: textOrNull(value.nextCursor) };
}
