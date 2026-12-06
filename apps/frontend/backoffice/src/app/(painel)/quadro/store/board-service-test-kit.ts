import {
  type ApiErrorKind,
  type ApiResult,
  failed,
  succeeded,
} from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type {
  BoardDetails,
  BoardRuleName,
  BoardSummary,
  CardData,
  ColumnData,
  WipData,
} from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';

import type { BoardServiceApi } from './intent-requests';

export interface CardSeed {
  readonly id: string;
  readonly title: string;
}

export interface ColumnSeed {
  readonly id: string;
  readonly name: string;
  readonly wip?: WipData;
  readonly locked?: boolean;
  readonly cards?: readonly CardSeed[];
}

export interface BoardSeed {
  readonly id: string;
  readonly name: string;
  readonly codePrefix?: string;
  readonly columns?: readonly ColumnSeed[];
}

/** O que o serviço simulado recebeu: a rota (pelo nome do método), a chave da intenção e a revisão do `If-Match`. */
export interface ReceivedCall {
  readonly method: string;
  readonly idempotencyKey?: string;
  readonly revision?: number;
}

interface FakeCard {
  id: string;
  columnId: string;
  number: number;
  title: string;
  description: string;
  revision: number;
}

interface FakeColumn {
  id: string;
  name: string;
  wip: WipData | null;
  hidden: boolean;
  locked: boolean;
  revision: number;
  cards: FakeCard[];
}

interface FakeBoard {
  id: string;
  name: string;
  codePrefix: string;
  rules: BoardRuleName[];
  doneColumnId: string | null;
  revision: number;
  columns: FakeColumn[];
}

/**
 * As rotas do `board` simuladas em memória, na porta do quadro: guardam quadros, colunas e cards, conferem revisão,
 * limite rígido e coluna travada como o serviço, repetem a resposta da mesma chave e falham quando o teste pede.
 */
export interface FakeBoardService extends BoardServiceApi {
  readonly calls: readonly ReceivedCall[];
  readonly seed: (board: BoardSeed) => void;
  /** A próxima chamada do método falha assim; a falha não consome a chave. */
  readonly failNext: (method: string, failure: SimulatedFailure) => void;
  /** Muda o card por fora, como outra pessoa, subindo a revisão dele. */
  readonly editElsewhere: (cardId: string, title: string) => void;
  /** Itens por página na leitura da lista de quadros e das colunas. */
  pageSize: number;
}

export interface SimulatedFailure {
  readonly kind: ApiErrorKind;
  readonly status?: number;
  readonly code?: string;
}

function refusal(status: number, code: string) {
  const kind: ApiErrorKind =
    status === 412 ? 'conflict' : status >= 500 ? 'server' : 'unexpected';
  return failed({
    kind,
    status,
    problem: { type: code, title: code, status },
  });
}

function summaryOf(board: FakeBoard): BoardSummary {
  let cardCount = 0;
  for (const column of board.columns) {
    cardCount += column.cards.length;
  }
  return {
    id: board.id,
    name: board.name,
    codePrefix: board.codePrefix,
    rules: board.rules,
    doneColumnId: board.doneColumnId,
    labels: [],
    cardCount,
    legacyBindings: null,
    revision: board.revision,
  };
}

function columnOf(column: FakeColumn): ColumnData {
  return {
    id: column.id,
    name: column.name,
    wip: column.wip,
    hidden: column.hidden,
    locked: column.locked,
    cardCount: column.cards.length,
    revision: column.revision,
  };
}

function cardOf(board: FakeBoard, card: FakeCard): CardData {
  return {
    id: card.id,
    boardId: board.id,
    columnId: card.columnId,
    number: card.number,
    code: `${board.codePrefix}-${card.number}`,
    title: card.title,
    description: card.description,
    typeId: null,
    fields: {},
    labelIds: [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: null,
    attachmentCount: 0,
    parentId: null,
    blockedBy: [],
    relatedCardIds: [],
    children: { total: 0, done: 0 },
    legacyProcess: null,
    legacyStepOf: null,
    revision: card.revision,
  };
}

function isFull(column: FakeColumn): boolean {
  return column.wip?.strict === true && column.cards.length >= column.wip.limit;
}

export function createFakeBoardService(): FakeBoardService {
  const boards = new Map<string, FakeBoard>();
  const calls: ReceivedCall[] = [];
  const failures = new Map<string, SimulatedFailure>();
  const receipts = new Map<string, ApiResult<unknown>>();
  let sequence = 0;

  function nextId(prefix: string): string {
    sequence += 1;
    return `${prefix}-${sequence}`;
  }

  function findColumn(columnId: string) {
    for (const board of boards.values()) {
      const column = board.columns.find((item) => item.id === columnId);
      if (column) {
        return { board, column };
      }
    }
    return undefined;
  }

  function findCard(cardId: string) {
    for (const board of boards.values()) {
      for (const column of board.columns) {
        const card = column.cards.find((item) => item.id === cardId);
        if (card) {
          return { board, column, card };
        }
      }
    }
    return undefined;
  }

  interface Handled {
    readonly method: string;
    readonly idempotencyKey?: string;
    readonly revision?: number;
  }

  async function handle<T>(
    call: Handled,
    run: () => ApiResult<T>,
  ): Promise<ApiResult<T>> {
    calls.push({
      method: call.method,
      idempotencyKey: call.idempotencyKey,
      revision: call.revision,
    });
    const failure = failures.get(call.method);
    if (failure) {
      failures.delete(call.method);
      return failure.code === undefined
        ? failed({ kind: failure.kind, status: failure.status })
        : refusal(failure.status ?? 500, failure.code);
    }
    const key = call.idempotencyKey;
    const receipt = key === undefined ? undefined : receipts.get(key);
    if (receipt) {
      return receipt as ApiResult<T>;
    }
    const result = run();
    if (key !== undefined && result.ok) {
      receipts.set(key, result);
    }
    return result;
  }

  function onBoard<T>(
    boardId: string,
    run: (board: FakeBoard) => ApiResult<T>,
  ): ApiResult<T> {
    const board = boards.get(boardId);
    return board ? run(board) : refusal(404, 'not_found');
  }

  function onColumn<T>(
    columnId: string,
    run: (board: FakeBoard, column: FakeColumn) => ApiResult<T>,
  ): ApiResult<T> {
    const found = findColumn(columnId);
    return found ? run(found.board, found.column) : refusal(404, 'not_found');
  }

  function changedBoard(board: FakeBoard): ApiResult<BoardSummary> {
    board.revision += 1;
    return succeeded(summaryOf(board));
  }

  function changedColumn(column: FakeColumn): ApiResult<ColumnData> {
    column.revision += 1;
    return succeeded(columnOf(column));
  }

  const board: BoardApi = {
    listBoards: (listing) =>
      handle({ method: 'listBoards' }, () => {
        const all = [...boards.values()];
        const start = Number(listing.cursor ?? '0');
        const end = start + service.pageSize;
        return succeeded({
          items: all.slice(start, end).map(summaryOf),
          nextCursor: end < all.length ? String(end) : null,
        });
      }),
    createBoard: (creation) =>
      handle({ method: 'createBoard', ...creation }, () => {
        const created: FakeBoard = {
          id: nextId('b'),
          name: creation.name,
          codePrefix: creation.codePrefix ?? 'QD',
          rules: [],
          doneColumnId: null,
          revision: 1,
          columns: [],
        };
        boards.set(created.id, created);
        return succeeded(summaryOf(created));
      }),
    viewBoard: ({ boardId }) =>
      handle({ method: 'viewBoard' }, () =>
        onBoard(boardId, (found) => {
          const details: BoardDetails = {
            ...summaryOf(found),
            columns: found.columns.map(columnOf),
            cardTypes: [],
          };
          return succeeded(details);
        }),
      ),
    changeBoard: (change) =>
      handle({ method: 'changeBoard', ...change }, () =>
        onBoard(change.boardId, (found) => {
          if (change.revision !== found.revision) {
            return refusal(412, 'precondition_failed');
          }
          found.name = change.name ?? found.name;
          found.codePrefix = change.codePrefix ?? found.codePrefix;
          return changedBoard(found);
        }),
      ),
    removeBoard: (removal) =>
      handle({ method: 'removeBoard', ...removal }, () =>
        onBoard(removal.boardId, (found) => {
          if (summaryOf(found).cardCount > 0) {
            return refusal(409, 'board_has_cards');
          }
          boards.delete(found.id);
          return succeeded(undefined);
        }),
      ),
    chooseDoneColumn: (choice) =>
      handle({ method: 'chooseDoneColumn', ...choice }, () =>
        onBoard(choice.boardId, (found) => {
          found.doneColumnId = choice.columnId;
          return changedBoard(found);
        }),
      ),
    chooseRule: (choice) =>
      handle({ method: 'chooseRule', ...choice }, () =>
        onBoard(choice.boardId, (found) => {
          const others = found.rules.filter((rule) => rule !== choice.rule);
          found.rules = choice.enabled ? [...others, choice.rule] : others;
          return changedBoard(found);
        }),
      ),
    addColumn: (creation) =>
      handle({ method: 'addColumn', ...creation }, () =>
        onBoard(creation.boardId, (found) => {
          const column: FakeColumn = {
            id: nextId('c'),
            name: creation.name,
            wip: null,
            hidden: false,
            locked: false,
            revision: 1,
            cards: [],
          };
          found.columns.push(column);
          return succeeded(columnOf(column));
        }),
      ),
    renameColumn: (rename) =>
      handle({ method: 'renameColumn', ...rename }, () =>
        onColumn(rename.columnId, (_board, column) => {
          if (rename.revision !== column.revision) {
            return refusal(412, 'precondition_failed');
          }
          column.name = rename.name;
          return changedColumn(column);
        }),
      ),
    removeColumn: (removal) =>
      handle({ method: 'removeColumn', ...removal }, () =>
        onColumn(removal.columnId, (found, column) => {
          if (column.cards.length > 0) {
            return refusal(409, 'column_has_cards');
          }
          found.columns = found.columns.filter((item) => item !== column);
          return succeeded(undefined);
        }),
      ),
    moveColumn: (move) =>
      handle({ method: 'moveColumn', ...move }, () =>
        onColumn(move.columnId, (found, column) => {
          const others = found.columns.filter((item) => item !== column);
          others.splice(move.index, 0, column);
          found.columns = others;
          return changedColumn(column);
        }),
      ),
    showColumn: (visibility) =>
      handle({ method: 'showColumn', ...visibility }, () =>
        onColumn(visibility.columnId, (_board, column) => {
          column.hidden = visibility.hidden;
          return changedColumn(column);
        }),
      ),
    lockColumn: (lock) =>
      handle({ method: 'lockColumn', ...lock }, () =>
        onColumn(lock.columnId, (_board, column) => {
          column.locked = lock.locked;
          return changedColumn(column);
        }),
      ),
    chooseWipLimit: (choice) =>
      handle({ method: 'chooseWipLimit', ...choice }, () =>
        onColumn(choice.columnId, (_board, column) => {
          if (choice.limit !== null && choice.limit < column.cards.length) {
            return refusal(409, 'column_wip_below_occupancy');
          }
          column.wip =
            choice.limit === null
              ? null
              : { limit: choice.limit, strict: choice.strict };
          return changedColumn(column);
        }),
      ),
  };

  const service: FakeBoardService = {
    board,
    cards: createFakeCardApi(),
    calls,
    pageSize: 20,
    seed(seed) {
      boards.set(seed.id, {
        id: seed.id,
        name: seed.name,
        codePrefix: seed.codePrefix ?? 'QD',
        rules: [],
        doneColumnId: null,
        revision: 1,
        columns: (seed.columns ?? []).map((column) => ({
          id: column.id,
          name: column.name,
          wip: column.wip ?? null,
          hidden: false,
          locked: column.locked ?? false,
          revision: 1,
          cards: (column.cards ?? []).map((card) => {
            sequence += 1;
            return {
              id: card.id,
              columnId: column.id,
              number: sequence,
              title: card.title,
              description: '',
              revision: 1,
            };
          }),
        })),
      });
    },
    failNext(method, failure) {
      failures.set(method, failure);
    },
    editElsewhere(cardId, title) {
      const found = findCard(cardId);
      if (found) {
        found.card.title = title;
        found.card.revision += 1;
      }
    },
  };

  function createFakeCardApi(): CardApi {
    return {
      listCards: (listing) =>
        handle({ method: 'listCards' }, () =>
          onColumn(listing.columnId, (found, column) => {
            const start = Number(listing.cursor ?? '0');
            const end = start + service.pageSize;
            const items = column.cards
              .slice(start, end)
              .map((card) => cardOf(found, card));
            const nextCursor = end < column.cards.length ? String(end) : null;
            return succeeded({ items, nextCursor });
          }),
        ),
      createCard: (creation) =>
        handle({ method: 'createCard', ...creation }, () =>
          onColumn(creation.columnId, (found, column) => {
            if (isFull(column)) {
              return refusal(409, 'column_wip_limit');
            }
            sequence += 1;
            const card: FakeCard = {
              id: `k-${sequence}`,
              columnId: column.id,
              number: sequence,
              title: creation.title,
              description: creation.description ?? '',
              revision: 1,
            };
            column.cards.push(card);
            return succeeded(cardOf(found, card));
          }),
        ),
      viewCard: ({ cardId }) =>
        handle({ method: 'viewCard' }, () => {
          const found = findCard(cardId);
          return found
            ? succeeded(cardOf(found.board, found.card))
            : refusal(404, 'not_found');
        }),
      editCard: (edit) =>
        handle({ method: 'editCard', ...edit }, () => {
          const found = findCard(edit.cardId);
          if (!found) {
            return refusal(404, 'not_found');
          }
          if (edit.revision !== found.card.revision) {
            return refusal(412, 'precondition_failed');
          }
          found.card.title = edit.title ?? found.card.title;
          found.card.description =
            edit.description === undefined
              ? found.card.description
              : (edit.description ?? '');
          found.card.revision += 1;
          return succeeded(cardOf(found.board, found.card));
        }),
      moveCard: (move) =>
        handle({ method: 'moveCard', ...move }, () => {
          const from = findCard(move.cardId);
          const to = findColumn(move.columnId);
          if (!from || !to) {
            return refusal(404, 'not_found');
          }
          const changesColumn = from.column !== to.column;
          if (from.column.locked || to.column.locked) {
            return refusal(409, 'column_locked');
          }
          if (changesColumn && isFull(to.column)) {
            return refusal(409, 'column_wip_limit');
          }
          from.column.cards = from.column.cards.filter(
            (card) => card !== from.card,
          );
          const before = to.column.cards.findIndex(
            (card) => card.id === move.beforeCardId,
          );
          const at = before >= 0 ? before : to.column.cards.length;
          to.column.cards.splice(at, 0, from.card);
          from.card.columnId = to.column.id;
          from.card.revision += 1;
          return succeeded(cardOf(from.board, from.card));
        }),
    };
  }

  return service;
}
