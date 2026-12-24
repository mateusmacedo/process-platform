import { isDataKey } from '@/shared/process/data-keys';
import { toFieldCheck } from '@/shared/process/field-check';
import { toFileRules } from '@/shared/process/field-parsing';
import { SUBFIELD_TYPES } from '@/shared/process/fields';
import { isFileReference } from '@/shared/process/file-reference';
import { LIST_ITEM_TYPES } from '@/shared/process/item-values';
import {
  isDataList,
  isFilledText,
  isPositiveInteger,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import type { Page } from './board-contract';
import { toPage } from './board-contract-readers';
import { toCollectionItem } from './collection-item-contract';
import { toFieldValues } from './field-values-contract';
import { toTaskAttributes } from './task-attributes-contract';
import {
  ANYONE,
  type DecisionAction,
  type DecisionReceipt,
  TASK_STATES,
  type TaskAssignee,
  type TaskAssigneeKind,
  type TaskClaim,
  type TaskData,
  type TaskDecisionData,
  type TaskException,
  type TaskField,
  type TaskFieldType,
  type TaskOption,
  type TaskResolution,
  type TaskValue,
} from './task-contract';

const ASSIGNEE_KINDS: readonly TaskAssigneeKind[] = [
  'person',
  'role',
  'anyone',
];

const RESOLUTIONS: readonly TaskResolution[] = ['complete', 'choose'];

const DECISION_ACTIONS: readonly DecisionAction[] = [
  'complete',
  'choose',
  'raise',
];

const TASK_FIELD_TYPES: readonly TaskFieldType[] = [
  'text',
  'long-text',
  'number',
  'date',
  'choice',
  'checkbox',
  'list',
  'group',
  'file',
];

/** Lê um caminho da etapa; `null` quando sai do formato. */
export function toOption(value: unknown): TaskOption | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: isFilledText(value.name) ? value.name : value.id,
  };
}

function toException(value: unknown): TaskException | null {
  const option = toOption(value);
  if (option === null || !isRecord(value)) {
    return null;
  }
  return { ...option, interrupting: value.interrupting !== false };
}

function toOptionText(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

interface TypedValueParams {
  readonly type: TaskFieldType;
  /** O `itemType` ou os `fields` como vieram do contrato. */
  readonly value: unknown;
}

/** O tipo dos itens da lista de valores; o campo de outro tipo não tem, e a lista sem tipo conhecido fica fora do contrato. */
function itemTypeOf({
  type,
  value,
}: TypedValueParams): Pick<TaskField, 'itemType'> | null {
  if (type !== 'list') {
    return {};
  }
  const itemType = knownOption({ value, options: LIST_ITEM_TYPES });
  return itemType === undefined ? null : { itemType };
}

/** O nome do campo na regra e a regra dele; ausentes no formulário sem regra. */
function ruleOf(
  value: Record<string, unknown>,
): Pick<TaskField, 'key' | 'visibleWhen'> {
  const { key, visibleWhen } = value;
  return {
    ...(isDataKey(key) ? { key } : {}),
    ...(isFilledText(visibleWhen) ? { visibleWhen } : {}),
  };
}

/** Lê um subcampo; `null` quando sai do formato ou é de um tipo que a linha não aceita. */
/** O subcampo não tem conferência por API. */
function withoutCheck({ check, ...field }: TaskField): TaskField {
  return field;
}

function toSubfield(value: unknown): TaskField | null {
  if (
    !isRecord(value) ||
    knownOption({ value: value.type, options: SUBFIELD_TYPES }) === undefined
  ) {
    return null;
  }
  const field = toField(value);
  return field === null ? null : withoutCheck(field);
}

/** Os subcampos do grupo; o campo de outro tipo não tem, e o grupo sem eles fica fora do contrato. */
function subfieldsOf({
  type,
  value,
}: TypedValueParams): Pick<TaskField, 'fields'> | null {
  if (type !== 'group') {
    return {};
  }
  const fields = listOf(value, toSubfield);
  return fields === null || fields.length === 0 ? null : { fields };
}

/** As regras do campo de arquivo; o campo de outro tipo não tem, e o de arquivo sem elas fica fora do contrato. */
function fileRulesOf({
  type,
  value,
}: TypedValueParams): Pick<TaskField, 'file'> | null {
  if (type !== 'file') {
    return {};
  }
  const file = toFileRules(value);
  return file === undefined ? null : { file };
}

function checkOf({ type, value }: TypedValueParams): Pick<TaskField, 'check'> {
  const check = type === 'text' ? toFieldCheck(value) : undefined;
  return check === undefined ? {} : { check };
}

/** Lê um campo da tarefa; `null` quando sai do formato. */
export function toField(value: unknown): TaskField | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const type = knownOption({ value: value.type, options: TASK_FIELD_TYPES });
  if (type === undefined) {
    return null;
  }
  const items = itemTypeOf({ type, value: value.itemType });
  const subfields = subfieldsOf({ type, value: value.fields });
  const rules = fileRulesOf({ type, value: value.file });
  if (items === null || subfields === null || rules === null) {
    return null;
  }
  const options = listOf(value.options ?? [], toOptionText);
  return {
    id: value.id,
    label: isFilledText(value.label) ? value.label : value.id,
    type,
    required: value.required === true,
    ...(type === 'choice' ? { options: options ?? [] } : {}),
    ...items,
    ...subfields,
    ...rules,
    ...checkOf({ type, value: value.check }),
    ...ruleOf(value),
  };
}

function toValue(value: unknown): TaskValue | undefined {
  if (Array.isArray(value)) {
    return isDataList(value) ? value : undefined;
  }
  const known =
    value === null ||
    isFileReference(value) ||
    typeof value === 'string' ||
    typeof value === 'number' ||
    typeof value === 'boolean';
  return known ? value : undefined;
}

function toValues(value: unknown): Record<string, TaskValue> {
  const values: Record<string, TaskValue> = {};
  if (!isRecord(value)) {
    return values;
  }
  for (const [id, entry] of Object.entries(value)) {
    const read = toValue(entry);
    if (read !== undefined) {
      values[id] = read;
    }
  }
  return values;
}

function textOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

/**
 * O responsável como o serviço o grava; o que sai do formato (a pessoa ou o papel sem id, a forma desconhecida, a
 * tarefa gravada antes do campo) lê como qualquer membro, como o `task` lê a tarefa antiga.
 */
function toAssignee(value: unknown): TaskAssignee {
  if (!isRecord(value)) {
    return ANYONE;
  }
  const kind = knownOption({ value: value.kind, options: ASSIGNEE_KINDS });
  if (kind === undefined || kind === 'anyone' || !isFilledText(value.id)) {
    return ANYONE;
  }
  return { kind, id: value.id };
}

function toClaim(value: unknown): TaskClaim | null {
  if (!isRecord(value) || !isFilledText(value.personId)) {
    return null;
  }
  return {
    personId: value.personId,
    claimedAt: isFilledText(value.claimedAt) ? value.claimedAt : '',
  };
}

function uncheckedOf(
  value: unknown,
): Pick<TaskDecisionData, 'uncheckedFields'> {
  const ids = listOf(value ?? [], toOptionText) ?? [];
  return ids.length === 0 ? {} : { uncheckedFields: ids };
}

function toDecision(value: unknown): TaskDecisionData | null {
  if (!isRecord(value)) {
    return null;
  }
  const action = knownOption({
    value: value.action,
    options: DECISION_ACTIONS,
  });
  if (action === undefined) {
    return null;
  }
  return {
    action,
    exits: listOf(value.exits ?? [], toOptionText) ?? [],
    values: toValues(value.values),
    note: textOrNull(value.note),
    exception: textOrNull(value.exception),
    decidedBy: isFilledText(value.decidedBy) ? value.decidedBy : '',
    decidedAt: isFilledText(value.decidedAt) ? value.decidedAt : '',
    ...uncheckedOf(value.uncheckedFields),
  };
}

interface TaskIdentity {
  readonly taskId: string;
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly step: string;
}

function identityOf(value: UnknownRecord): TaskIdentity | null {
  const { taskId, runId, cardId, boardId, processId, processVersion, step } =
    value;
  if (
    !isFilledText(taskId) ||
    !isFilledText(runId) ||
    !isFilledText(cardId) ||
    !isFilledText(boardId) ||
    !isFilledText(processId) ||
    !isPositiveInteger(processVersion) ||
    !isFilledText(step)
  ) {
    return null;
  }
  return { taskId, runId, cardId, boardId, processId, processVersion, step };
}

interface TaskLists {
  readonly choices: readonly TaskOption[];
  readonly exceptions: readonly TaskException[];
  readonly fields: readonly TaskField[];
}

function listsOf(value: UnknownRecord): TaskLists | null {
  const choices = listOf(value.choices ?? [], toOption);
  const exceptions = listOf(value.exceptions ?? [], toException);
  const fields = listOf(value.fields ?? [], toField);
  if (choices === null || exceptions === null || fields === null) {
    return null;
  }
  return { choices, exceptions, fields };
}

/** Lê uma tarefa do contrato do `task`; `null` quando ela sai do formato. */
export function toTask(value: unknown): TaskData | null {
  if (!isRecord(value)) {
    return null;
  }
  const identity = identityOf(value);
  const lists = listsOf(value);
  const attributes = toTaskAttributes(value);
  const state = knownOption({ value: value.state, options: TASK_STATES });
  const resolution = knownOption({
    value: value.resolution,
    options: RESOLUTIONS,
  });
  if (
    identity === null ||
    lists === null ||
    attributes === null ||
    state === undefined ||
    resolution === undefined ||
    !isFilledText(value.nodeKind)
  ) {
    return null;
  }
  return {
    ...identity,
    ...attributes,
    stepName: isFilledText(value.stepName) ? value.stepName : identity.step,
    state,
    nodeKind: value.nodeKind,
    resolution,
    ...lists,
    initialValues: toFieldValues(value.initialValues),
    decision: toDecision(value.decision),
    openedAt: isFilledText(value.openedAt) ? value.openedAt : '',
    rejection: isFilledText(value.rejection) ? value.rejection : null,
    assignee: toAssignee(value.assignee),
    claim: toClaim(value.claim),
    dueAt: textOrNull(value.dueAt),
    item: toCollectionItem(value.item) ?? undefined,
    description: textOrNull(value.description) ?? undefined,
  };
}

/** Lê uma página de tarefas; `null` quando alguma sai do formato. */
export function toTaskPage(value: unknown): Page<TaskData> | null {
  return toPage({ value, read: toTask });
}

/** Lê o recibo da decisão; `null` quando ele sai do formato. */
export function toDecisionReceipt(value: unknown): DecisionReceipt | null {
  if (!isRecord(value) || !isFilledText(value.taskId)) {
    return null;
  }
  const decision = toDecision(value.decision);
  if (decision === null) {
    return null;
  }
  const state = value.state === 'open' ? 'open' : 'decided';
  return { taskId: value.taskId, state, decision };
}
