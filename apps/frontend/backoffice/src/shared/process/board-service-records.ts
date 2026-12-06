import type {
  BoardDetails,
  BoardSummary,
  CardData,
  ColumnData,
  Page,
} from '@/shared/api/board-contract';

import { isRecord, type UnknownRecord } from './stored-values';

const DEFAULT_CODE_PREFIX = 'QD';
const ARCHIVED_AT = '2026-11-25T10:00:00.000Z';

export interface ServiceCardParams {
  readonly id: string;
  readonly number: number;
  readonly title: string;
  readonly assigneeId?: string;
  /** A execução do processo, no campo de transição `legacyProcess`; o que não é objeto deixa o card sem. */
  readonly process?: unknown;
  /** A etapa do pai que o card executa, no campo de transição `legacyStepOf`. */
  readonly stepOf?: unknown;
}

function recordOrNull(value: unknown): UnknownRecord | null {
  return isRecord(value) ? value : null;
}

/** Um cartão como o serviço `board` devolve; o serviço simulado preenche o quadro e a coluna ao guardá-lo. */
export function serviceCard(params: ServiceCardParams): CardData {
  const { id, number, title, assigneeId, process, stepOf } = params;
  return {
    id,
    boardId: '',
    columnId: '',
    number,
    code: `${DEFAULT_CODE_PREFIX}-${number}`,
    title,
    description: '',
    typeId: null,
    fields: {},
    labelIds: [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: assigneeId ?? null,
    attachmentCount: 0,
    parentId: null,
    blockedBy: [],
    relatedCardIds: [],
    children: { total: 0, done: 0 },
    archived: null,
    legacyProcess: recordOrNull(process),
    legacyStepOf: recordOrNull(stepOf),
    revision: 1,
  };
}

export interface FakeServiceColumn {
  readonly id: string;
  readonly cards: readonly CardData[];
}

/** Um quadro do serviço `board` como o teste o descreve: as colunas na ordem, com os cards de cada uma. */
export interface FakeServiceBoard {
  readonly id: string;
  readonly name: string;
  /** Prefixo dos códigos dos cards; sem ele, `QD`. */
  readonly codePrefix?: string;
  /** O campo de transição do quadro, com os roteiros dos processos; sem ele, `null`. */
  readonly legacyBindings?: UnknownRecord | null;
  readonly columns: readonly FakeServiceColumn[];
  /** Cards arquivados: ficam fora das colunas, e só a leitura de um card os acha. */
  readonly archived?: readonly CardData[];
}

export interface PageParams<T> {
  readonly items: readonly T[];
  readonly cursor: string | undefined;
  readonly size: number;
}

/** Uma página da lista, do cursor (a posição inicial, em texto) até o tamanho da página. */
export function pageOf<T>(params: PageParams<T>): Page<T> {
  const { items, cursor, size } = params;
  const start = Number(cursor ?? '0');
  const end = start + size;
  return {
    items: items.slice(start, end),
    nextCursor: end < items.length ? String(end) : null,
  };
}

function columnData(column: FakeServiceColumn): ColumnData {
  return {
    id: column.id,
    name: column.id,
    wip: null,
    hidden: false,
    locked: false,
    cardCount: column.cards.length,
    revision: 1,
  };
}

export function summaryOf(board: FakeServiceBoard): BoardSummary {
  let cardCount = 0;
  for (const column of board.columns) {
    cardCount += column.cards.length;
  }
  return {
    id: board.id,
    name: board.name,
    codePrefix: board.codePrefix ?? DEFAULT_CODE_PREFIX,
    rules: [],
    doneColumnId: null,
    labels: [],
    cardCount,
    legacyBindings: board.legacyBindings ?? null,
    revision: 1,
  };
}

export function detailsOf(board: FakeServiceBoard): BoardDetails {
  return {
    ...summaryOf(board),
    columns: board.columns.map(columnData),
    cardTypes: [],
  };
}

/** O quadro com cada card apontando para o quadro e a coluna dele, e os arquivados marcados como tal. */
export function placed(board: FakeServiceBoard): FakeServiceBoard {
  const columns: FakeServiceColumn[] = [];
  for (const column of board.columns) {
    const cards: CardData[] = [];
    for (const card of column.cards) {
      cards.push({ ...card, boardId: board.id, columnId: column.id });
    }
    columns.push({ id: column.id, cards });
  }
  const archived: CardData[] = [];
  for (const card of board.archived ?? []) {
    const at = card.archived ?? { at: ARCHIVED_AT, rootId: card.id };
    archived.push({ ...card, boardId: board.id, archived: at });
  }
  return { ...board, columns, archived };
}

export function cardsOf(board: FakeServiceBoard): readonly CardData[] {
  const cards: CardData[] = [];
  for (const column of board.columns) {
    cards.push(...column.cards);
  }
  cards.push(...(board.archived ?? []));
  return cards;
}
