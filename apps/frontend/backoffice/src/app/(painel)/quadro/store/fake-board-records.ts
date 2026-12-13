import { type ApiFailure, failed, kindOfStatus } from '@/shared/api/api-result';
import type {
  ArchivedData,
  BoardRuleName,
  CapacityWaitData,
  CardFieldValue,
  CardTypeData,
  LabelData,
  Page,
  WipData,
} from '@/shared/api/board-contract';
import type { ProblemField } from '@/shared/api/problem';
import type { UnknownRecord } from '@/shared/process/stored-values';

/** A pessoa que age no serviço simulado: quem escreve os comentários e anexa os arquivos. */
export const CURRENT_PERSON_ID = 'p-me';

export interface FakeChecklistItem {
  readonly id: string;
  readonly text: string;
  readonly done: boolean;
}

export interface FakeComment {
  readonly id: string;
  readonly authorId: string;
  readonly text: string;
  readonly createdAt: string;
}

export interface FakeAttachment {
  readonly id: string;
  readonly name: string;
  readonly kind: 'file' | 'link';
  /** Vazio no link. */
  readonly mediaType: string;
  readonly url: string | null;
  /** O arquivo em base64; vazio no link. */
  readonly content: string;
  readonly addedBy: string;
  readonly addedAt: string;
}

export interface FakeCard {
  readonly id: string;
  readonly columnId: string;
  readonly number: number;
  readonly title: string;
  readonly description: string;
  readonly typeId: string | null;
  readonly fields: Readonly<Record<string, CardFieldValue>>;
  readonly labelIds: readonly string[];
  readonly dueDate: string | null;
  readonly dueDone: boolean;
  readonly checklist: readonly FakeChecklistItem[];
  readonly assigneeId: string | null;
  readonly parentId: string | null;
  readonly blockedBy: readonly string[];
  readonly relatedCardIds: readonly string[];
  readonly archived: ArchivedData | null;
  readonly runId: string | null;
  readonly startPending: boolean;
  readonly delegatedTaskId: string | null;
  readonly capacityWait: CapacityWaitData | null;
  readonly comments: readonly FakeComment[];
  readonly attachments: readonly FakeAttachment[];
  readonly revision: number;
}

export interface FakeColumn {
  readonly id: string;
  readonly name: string;
  readonly wip: WipData | null;
  readonly hidden: boolean;
  readonly locked: boolean;
  readonly revision: number;
  /** Os cards da coluna, inclusive os arquivados, que continuam aqui para voltar. */
  readonly cards: readonly FakeCard[];
}

export interface FakeCardType {
  readonly id: string;
  readonly name: string;
  readonly color: CardTypeData['color'];
  readonly fields: UnknownRecord;
  readonly revision: number;
}

export interface FakeBoard {
  readonly id: string;
  readonly name: string;
  readonly codePrefix: string;
  readonly rules: readonly BoardRuleName[];
  readonly doneColumnId: string | null;
  readonly labels: readonly LabelData[];
  readonly cardTypes: readonly FakeCardType[];
  readonly revision: number;
  readonly columns: readonly FakeColumn[];
}

export interface FoundColumn {
  readonly board: FakeBoard;
  readonly column: FakeColumn;
}

export interface FoundCard extends FoundColumn {
  readonly card: FakeCard;
}

export interface RefusalParams {
  readonly status: number;
  readonly code: string;
  readonly fields?: readonly ProblemField[];
  /** O que a pessoa pode fazer no lugar, como no `409 card_guarded_column`. */
  readonly allowedActions?: readonly string[];
}

export const NOT_FOUND: RefusalParams = { status: 404, code: 'not_found' };
export const CONFLICT: RefusalParams = { status: 409, code: 'conflict' };
export const STALE_REVISION: RefusalParams = {
  status: 412,
  code: 'precondition_failed',
};

/** A recusa do serviço, com o `code` no problema e, quando houver, os campos recusados. */
export function refusal(params: RefusalParams): ApiFailure {
  const { status, code, fields, allowedActions } = params;
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: {
      type: code,
      title: code,
      status,
      ...(fields ? { fields } : {}),
      ...(allowedActions ? { allowedActions } : {}),
    },
  });
}

export interface PageOfParams<T> {
  readonly items: readonly T[];
  readonly cursor: string | undefined;
  readonly size: number;
}

/** Uma página da lista, do cursor (a posição inicial, em texto) até o tamanho da página. */
export function pageOf<T>({ items, cursor, size }: PageOfParams<T>): Page<T> {
  const start = Number(cursor ?? '0');
  const end = start + size;
  return {
    items: items.slice(start, end),
    nextCursor: end < items.length ? String(end) : null,
  };
}

export function activeCards(column: FakeColumn): readonly FakeCard[] {
  return column.cards.filter((card) => card.archived === null);
}

export function boardCards(board: FakeBoard): readonly FakeCard[] {
  return board.columns.flatMap((column) => column.cards);
}

export function isFull(column: FakeColumn): boolean {
  const occupancy = activeCards(column).length;
  return column.wip?.strict === true && occupancy >= column.wip.limit;
}

export interface CardOnBoardParams {
  readonly board: FakeBoard;
  readonly card: FakeCard;
}

export function childrenOf({
  board,
  card,
}: CardOnBoardParams): readonly FakeCard[] {
  return boardCards(board).filter(
    (other) => other.parentId === card.id && other.archived === null,
  );
}

/** Este card e os descendentes dele que estão nas colunas, o pai antes dos filhos. */
export function treeOf({
  board,
  card,
}: CardOnBoardParams): readonly FakeCard[] {
  const tree = [card];
  for (const member of tree) {
    tree.push(...childrenOf({ board, card: member }));
  }
  return tree;
}
