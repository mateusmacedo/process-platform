import {
  isCount,
  isFilledText,
  isRecord,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';

/** Cor de etiqueta e de tipo de cartão no contrato do serviço `board`. */
export type BoardColor =
  | 'danger'
  | 'warning'
  | 'success'
  | 'info'
  | 'primary'
  | 'secondary';

/** Regra do quadro, pelo nome do contrato. */
export type BoardRuleName =
  | 'parentWaitsChildren'
  | 'parentFollowsChildren'
  | 'doneWaitsProcess'
  | 'processEndMovesCard'
  | 'doneWaitsBlockers'
  | 'childInherits';

/** Valor de um campo do tipo do cartão: texto (inclusive data `AAAA-MM-DD` e opção da lista), número ou sim e não. */
export type CardFieldValue = string | number | boolean;

/** Valores dos campos pelo nome; na escrita, `null` tira o valor do campo. */
export type CardFieldChanges = Readonly<Record<string, CardFieldValue | null>>;

export interface LabelData {
  readonly id: string;
  readonly name: string;
  readonly color: BoardColor;
}

export interface CardTypeData extends LabelData {
  /** Recorte de JSON Schema dos campos do tipo, como o serviço guardou. */
  readonly fields: UnknownRecord;
  readonly cardCount: number;
  readonly revision: number;
}

/** O quadro como a lista e os comandos de política devolvem. */
export interface BoardSummary {
  readonly id: string;
  readonly name: string;
  readonly codePrefix: string;
  readonly rules: readonly BoardRuleName[];
  readonly doneColumnId: string | null;
  readonly labels: readonly LabelData[];
  readonly cardCount: number;
  /** Campo de transição dos vínculos e roteiros do motor do navegador, opaco para o serviço. */
  readonly legacyBindings: UnknownRecord | null;
  readonly revision: number;
}

/** Limite de cartões da coluna; com `strict`, o serviço recusa a entrada além dele. */
export interface WipData {
  readonly limit: number;
  readonly strict: boolean;
}

export interface ColumnData {
  readonly id: string;
  readonly name: string;
  readonly wip: WipData | null;
  readonly hidden: boolean;
  readonly locked: boolean;
  readonly cardCount: number;
  readonly revision: number;
}

/** O quadro aberto: o resumo, as colunas na ordem da tela e o catálogo de tipos. */
export interface BoardDetails extends BoardSummary {
  readonly columns: readonly ColumnData[];
  readonly cardTypes: readonly CardTypeData[];
}

export interface ChecklistItemData {
  readonly id: string;
  readonly text: string;
  readonly done: boolean;
}

/** O arquivamento do cartão: quando, e qual cartão foi arquivado e o levou junto (ele mesmo, se foi o escolhido). */
export interface ArchivedData {
  readonly at: string;
  readonly rootId: string;
}

/** Filhos do cartão e quantos estão na coluna de conclusão. */
export interface ChildrenCount {
  readonly total: number;
  readonly done: number;
}

export interface CardData {
  readonly id: string;
  readonly boardId: string;
  readonly columnId: string;
  readonly number: number;
  readonly code: string;
  readonly title: string;
  readonly description: string;
  readonly typeId: string | null;
  readonly fields: UnknownRecord;
  readonly labelIds: readonly string[];
  readonly dueDate: string | null;
  readonly dueDone: boolean;
  readonly checklist: readonly ChecklistItemData[];
  readonly assigneeId: string | null;
  readonly attachmentCount: number;
  readonly parentId: string | null;
  readonly blockedBy: readonly string[];
  readonly relatedCardIds: readonly string[];
  readonly children: ChildrenCount;
  /** `null` nas colunas; preenchido no cartão arquivado. */
  readonly archived: ArchivedData | null;
  readonly legacyProcess: UnknownRecord | null;
  readonly legacyStepOf: UnknownRecord | null;
  readonly revision: number;
}

export interface Page<T> {
  readonly items: readonly T[];
  /** Cursor da página seguinte; `null` na última. */
  readonly nextCursor: string | null;
}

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

function countOr(value: unknown, fallback: number): number {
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
    cardCount: countOr(value.cardCount, 0),
    revision: countOr(value.revision, 0),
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
    cardCount: countOr(value.cardCount, 0),
    legacyBindings: recordOrNull(value.legacyBindings),
    revision: countOr(value.revision, 0),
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
    cardCount: countOr(value.cardCount, 0),
    revision: countOr(value.revision, 0),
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
  return { total: countOr(value.total, 0), done: countOr(value.done, 0) };
}

function archivedOf(value: unknown): ArchivedData | null {
  if (!isRecord(value) || !isFilledText(value.at)) {
    return null;
  }
  return { at: value.at, rootId: optionalText(value.rootId) ?? '' };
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
    number: countOr(value.number, 0),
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
    attachmentCount: countOr(value.attachmentCount, 0),
    parentId: textOrNull(value.parentId),
    blockedBy: texts(value.blockedBy),
    relatedCardIds: texts(value.relatedCardIds),
    children: childrenOf(value.children),
    archived: archivedOf(value.archived),
    legacyProcess: recordOrNull(value.legacyProcess),
    legacyStepOf: recordOrNull(value.legacyStepOf),
    revision: countOr(value.revision, 0),
  };
}

/** Lê uma página do contrato; `null` quando algum item não é lido. */
export function toPage<T>(
  value: unknown,
  read: (item: unknown) => T | null,
): Page<T> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items ?? [], read);
  if (items === null) {
    return null;
  }
  return { items, nextCursor: textOrNull(value.nextCursor) };
}
