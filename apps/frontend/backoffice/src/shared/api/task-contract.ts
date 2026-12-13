import type { CollectionItem } from '@/shared/process/collection-item';
import type { FieldValues } from '@/shared/process/fields';
import {
  type DataItem,
  LIST_ITEM_TYPES,
  type ListItemType,
} from '@/shared/process/item-values';
import {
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

/**
 * Onde a tarefa está: aberta, bloqueada pela pausa da execução, decidida, superada pelo processo, fechada ou vencida
 * (o prazo passou antes da decisão).
 */
export type TaskState =
  | 'open'
  | 'blocked'
  | 'decided'
  | 'superseded'
  | 'closed'
  | 'expired';

export const TASK_STATES: readonly TaskState[] = [
  'open',
  'blocked',
  'decided',
  'superseded',
  'closed',
  'expired',
];

/** Para quem é a tarefa: uma pessoa, um papel do workspace ou qualquer membro com a permissão. */
export type TaskAssigneeKind = 'person' | 'role' | 'anyone';

const ASSIGNEE_KINDS: readonly TaskAssigneeKind[] = [
  'person',
  'role',
  'anyone',
];

/** O responsável da tarefa: o id da pessoa ou do papel, e `null` em qualquer membro. */
export interface TaskAssignee {
  readonly kind: TaskAssigneeKind;
  readonly id: string | null;
}

/** A tarefa sem responsável: qualquer membro com a permissão responde por ela. */
export const ANYONE: TaskAssignee = { kind: 'anyone', id: null };

/** Quem assumiu a tarefa e quando (ISO 8601). */
export interface TaskClaim {
  readonly personId: string;
  readonly claimedAt: string;
}

/** Como a etapa se resolve: concluindo ou escolhendo o caminho. */
export type TaskResolution = 'complete' | 'choose';

const RESOLUTIONS: readonly TaskResolution[] = ['complete', 'choose'];

/** O que a pessoa faz com a tarefa: conclui, escolhe o caminho ou aciona uma exceção da etapa. */
export type DecisionAction = 'complete' | 'choose' | 'raise';

const DECISION_ACTIONS: readonly DecisionAction[] = [
  'complete',
  'choose',
  'raise',
];

export type TaskFieldType =
  | 'text'
  | 'long-text'
  | 'number'
  | 'date'
  | 'choice'
  | 'checkbox'
  | 'list';

const TASK_FIELD_TYPES: readonly TaskFieldType[] = [
  'text',
  'long-text',
  'number',
  'date',
  'choice',
  'checkbox',
  'list',
];

/** Um caminho que a etapa oferece. */
export interface TaskOption {
  readonly id: string;
  readonly name: string;
}

/** Uma exceção que a etapa aceita: a que interrompe fecha a etapa; a outra abre um caminho a mais e a etapa continua. */
export interface TaskException extends TaskOption {
  readonly interrupting: boolean;
}

/** Campo que a pessoa preenche ao decidir. */
export interface TaskField {
  readonly id: string;
  readonly label: string;
  readonly type: TaskFieldType;
  readonly required: boolean;
  /** Opções da lista; só o tipo `choice` tem. */
  readonly options?: readonly string[];
  /** Tipo dos itens; só o tipo `list` tem. */
  readonly itemType?: ListItemType;
}

/** Valor de um campo na decisão: texto, número, caixa marcada, nada ou os itens da lista de valores. */
export type TaskValue = string | number | boolean | null | readonly DataItem[];

export interface TaskDecisionData {
  readonly action: DecisionAction;
  readonly exits: readonly string[];
  readonly values: Readonly<Record<string, TaskValue>>;
  readonly note: string | null;
  readonly exception: string | null;
  readonly decidedBy: string;
  readonly decidedAt: string;
}

/**
 * A tarefa humana como o serviço `task` a devolve, sem dado técnico do motor. O `taskId` tem a forma
 * `<runId>.<activationId>`.
 */
export interface TaskData {
  readonly taskId: string;
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly step: string;
  readonly stepName: string;
  readonly state: TaskState;
  /** O tipo do bloco da etapa (`task`, `approval`, `decision`...), como o contrato o nomeia. */
  readonly nodeKind: string;
  readonly resolution: TaskResolution;
  readonly choices: readonly TaskOption[];
  readonly exceptions: readonly TaskException[];
  readonly fields: readonly TaskField[];
  /** Os valores com que os campos começam, calculados pelo processo, pelo id do campo; vazio sem nenhum calculado. */
  readonly initialValues: FieldValues;
  /** A decisão tomada; `null` enquanto ninguém decidiu. */
  readonly decision: TaskDecisionData | null;
  /** Desde quando a tarefa espera (ISO 8601). */
  readonly openedAt: string;
  /** Por que o processo recusou a última decisão, quando recusou; a tarefa volta a esperar. */
  readonly rejection: string | null;
  readonly assignee: TaskAssignee;
  /** Quem assumiu a tarefa; `null` enquanto ela está livre. */
  readonly claim: TaskClaim | null;
  /** Até quando a tarefa espera a decisão (ISO 8601); `null` sem prazo. */
  readonly dueAt: string | null;
  /** O item do "para cada" que a tarefa resolve; sem ele, a tarefa não é de um item. */
  readonly item?: CollectionItem;
  /** O texto que explica a tarefa, como o que desfazer numa tarefa de compensação; sem ele, a tarefa não tem descrição. */
  readonly description?: string;
}

/**
 * O recibo da decisão: gravada, a caminho do processo. A tarefa fica `decided`, ou continua `open` depois de uma
 * exceção que não interrompe a etapa.
 */
export interface DecisionReceipt {
  readonly taskId: string;
  readonly state: 'decided' | 'open';
  readonly decision: TaskDecisionData;
}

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

interface ItemTypeParams {
  readonly type: TaskFieldType;
  /** O `itemType` como veio do contrato. */
  readonly value: unknown;
}

/** O tipo dos itens da lista de valores; o campo de outro tipo não tem, e a lista sem tipo conhecido fica fora do contrato. */
function itemTypeOf({
  type,
  value,
}: ItemTypeParams): Pick<TaskField, 'itemType'> | null {
  if (type !== 'list') {
    return {};
  }
  const itemType = knownOption({ value, options: LIST_ITEM_TYPES });
  return itemType === undefined ? null : { itemType };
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
  if (items === null) {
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
  };
}

function isDataItem(value: unknown): value is DataItem {
  return typeof value === 'string' || typeof value === 'number';
}

function toValue(value: unknown): TaskValue | undefined {
  if (Array.isArray(value)) {
    return value.every(isDataItem) ? value : undefined;
  }
  const known =
    value === null ||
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
  const state = knownOption({ value: value.state, options: TASK_STATES });
  const resolution = knownOption({
    value: value.resolution,
    options: RESOLUTIONS,
  });
  if (
    identity === null ||
    lists === null ||
    state === undefined ||
    resolution === undefined ||
    !isFilledText(value.nodeKind)
  ) {
    return null;
  }
  return {
    ...identity,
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
