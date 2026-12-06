import { type ApiFailure, failed, kindOfStatus } from '@/shared/api/api-result';
import type {
  ArchivedData,
  BoardRuleName,
  BoardSummary,
  CardData,
  CardFieldValue,
  CardTypeData,
  ColumnData,
  LabelData,
  Page,
  WipData,
} from '@/shared/api/board-contract';
import type { ProblemField } from '@/shared/api/problem';
import type { UnknownRecord } from '@/shared/process/stored-values';

/** A pessoa que age no serviço simulado: quem escreve os comentários e anexa os arquivos. */
export const CURRENT_PERSON_ID = 'p-me';

export interface FakeChecklistItem {
  id: string;
  text: string;
  done: boolean;
}

export interface FakeComment {
  id: string;
  authorId: string;
  text: string;
  createdAt: string;
}

export interface FakeAttachment {
  id: string;
  name: string;
  kind: 'file' | 'link';
  /** Vazio no link. */
  mediaType: string;
  url: string | null;
  /** O arquivo em base64; vazio no link. */
  content: string;
  addedBy: string;
  addedAt: string;
}

export interface FakeCard {
  id: string;
  columnId: string;
  number: number;
  title: string;
  description: string;
  typeId: string | null;
  fields: Record<string, CardFieldValue>;
  labelIds: string[];
  dueDate: string | null;
  dueDone: boolean;
  checklist: FakeChecklistItem[];
  assigneeId: string | null;
  parentId: string | null;
  blockedBy: string[];
  relatedCardIds: string[];
  archived: ArchivedData | null;
  legacyProcess: UnknownRecord | null;
  legacyStepOf: UnknownRecord | null;
  comments: FakeComment[];
  attachments: FakeAttachment[];
  revision: number;
}

export interface FakeColumn {
  id: string;
  name: string;
  wip: WipData | null;
  hidden: boolean;
  locked: boolean;
  revision: number;
  /** Os cards da coluna, inclusive os arquivados, que continuam aqui para voltar. */
  cards: FakeCard[];
}

export interface FakeCardType {
  id: string;
  name: string;
  color: CardTypeData['color'];
  fields: UnknownRecord;
  revision: number;
}

export interface FakeBoard {
  id: string;
  name: string;
  codePrefix: string;
  rules: BoardRuleName[];
  doneColumnId: string | null;
  labels: LabelData[];
  cardTypes: FakeCardType[];
  legacyBindings: UnknownRecord | null;
  revision: number;
  columns: FakeColumn[];
}

export interface FoundColumn {
  readonly board: FakeBoard;
  readonly column: FakeColumn;
}

export interface FoundCard extends FoundColumn {
  readonly card: FakeCard;
}

/** A recusa do serviço, com o `code` no problema e, quando houver, os campos recusados. */
export function refusal(
  status: number,
  code: string,
  fields?: readonly ProblemField[],
): ApiFailure {
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: {
      type: code,
      title: code,
      status,
      ...(fields ? { fields } : {}),
    },
  });
}

/** Uma página da lista, do cursor (a posição inicial, em texto) até o tamanho da página. */
export function pageOf<T>(
  items: readonly T[],
  cursor: string | undefined,
  size: number,
): Page<T> {
  const start = Number(cursor ?? '0');
  const end = start + size;
  return {
    items: items.slice(start, end),
    nextCursor: end < items.length ? String(end) : null,
  };
}

export function activeCards(column: FakeColumn): FakeCard[] {
  return column.cards.filter((card) => card.archived === null);
}

export function boardCards(board: FakeBoard): FakeCard[] {
  return board.columns.flatMap((column) => column.cards);
}

export function isFull(column: FakeColumn): boolean {
  const occupancy = activeCards(column).length;
  return column.wip?.strict === true && occupancy >= column.wip.limit;
}

export function summaryOf(board: FakeBoard): BoardSummary {
  let cardCount = 0;
  for (const column of board.columns) {
    cardCount += activeCards(column).length;
  }
  return {
    id: board.id,
    name: board.name,
    codePrefix: board.codePrefix,
    rules: board.rules,
    doneColumnId: board.doneColumnId,
    labels: board.labels,
    cardCount,
    legacyBindings: board.legacyBindings,
    revision: board.revision,
  };
}

export function columnOf(column: FakeColumn): ColumnData {
  return {
    id: column.id,
    name: column.name,
    wip: column.wip,
    hidden: column.hidden,
    locked: column.locked,
    cardCount: activeCards(column).length,
    revision: column.revision,
  };
}

/** O tipo com a contagem dos cards dele, contando os arquivados, como o serviço faz. */
export function cardTypeOf(board: FakeBoard, type: FakeCardType): CardTypeData {
  const cardCount = boardCards(board).filter(
    (card) => card.typeId === type.id,
  ).length;
  return {
    id: type.id,
    name: type.name,
    color: type.color,
    fields: type.fields,
    cardCount,
    revision: type.revision,
  };
}

export function childrenOf(board: FakeBoard, card: FakeCard): FakeCard[] {
  return boardCards(board).filter(
    (other) => other.parentId === card.id && other.archived === null,
  );
}

export function cardOf(board: FakeBoard, card: FakeCard): CardData {
  const children = childrenOf(board, card);
  const done = children.filter(
    (child) => child.columnId === board.doneColumnId,
  );
  return {
    id: card.id,
    boardId: board.id,
    columnId: card.columnId,
    number: card.number,
    code: `${board.codePrefix}-${card.number}`,
    title: card.title,
    description: card.description,
    typeId: card.typeId,
    fields: card.fields,
    labelIds: card.labelIds,
    dueDate: card.dueDate,
    dueDone: card.dueDone,
    checklist: card.checklist,
    assigneeId: card.assigneeId,
    attachmentCount: card.attachments.length,
    parentId: card.parentId,
    blockedBy: card.blockedBy,
    relatedCardIds: card.relatedCardIds,
    children: { total: children.length, done: done.length },
    archived: card.archived,
    legacyProcess: card.legacyProcess,
    legacyStepOf: card.legacyStepOf,
    revision: card.revision,
  };
}

/** Os campos obrigatórios do tipo que ficaram sem valor. */
export function missingFields(
  type: FakeCardType,
  values: Readonly<Record<string, CardFieldValue>>,
): ProblemField[] {
  const required = Array.isArray(type.fields.required)
    ? type.fields.required
    : [];
  const missing: ProblemField[] = [];
  for (const name of required) {
    if (typeof name === 'string' && !Object.hasOwn(values, name)) {
      missing.push({ name, message: 'campo obrigatório' });
    }
  }
  return missing;
}

/** Os valores dos campos com as mudanças pedidas; `null` tira o valor do campo. */
export function withFieldChanges(
  current: Readonly<Record<string, CardFieldValue>>,
  changes: Readonly<Record<string, CardFieldValue | null>>,
): Record<string, CardFieldValue> {
  const next: Record<string, CardFieldValue> = {};
  for (const [name, value] of Object.entries(current)) {
    if (!Object.hasOwn(changes, name)) {
      next[name] = value;
    }
  }
  for (const [name, value] of Object.entries(changes)) {
    if (value !== null) {
      next[name] = value;
    }
  }
  return next;
}

/** Este card e os descendentes dele que estão nas colunas, o pai antes dos filhos. */
export function treeOf(board: FakeBoard, root: FakeCard): FakeCard[] {
  const tree = [root];
  for (const card of tree) {
    tree.push(...childrenOf(board, card));
  }
  return tree;
}
