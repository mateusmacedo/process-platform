import type { ApiResult } from '@/shared/api/api-result';
import { withCardChanged, withColumnChanged } from './fake-board-changes';
import {
  type FakeBoard,
  type FakeCard,
  type FakeColumn,
  type FoundCard,
  type FoundColumn,
  NOT_FOUND,
  refusal,
} from './fake-board-records';

export interface BoardChange {
  readonly boardId: string;
  readonly change: (board: FakeBoard) => FakeBoard;
}

export interface ColumnChange {
  readonly columnId: string;
  readonly change: (column: FakeColumn) => FakeColumn;
}

export interface CardChange {
  readonly cardId: string;
  readonly change: (card: FakeCard) => FakeCard;
}

export interface OnBoardParams<T> {
  readonly boardId: string;
  readonly run: (board: FakeBoard) => ApiResult<T>;
}

export interface OnColumnParams<T> {
  readonly columnId: string;
  readonly run: (found: FoundColumn) => ApiResult<T>;
}

export interface OnCardParams<T> {
  readonly cardId: string;
  readonly run: (found: FoundCard) => ApiResult<T>;
}

/**
 * Os quadros do serviço simulado. Cada registro é imutável: a mudança monta o quadro novo e o grava no lugar do
 * anterior, e quem leu o quadro antes continua com a versão que leu.
 */
export interface FakeBoards {
  readonly boards: () => readonly FakeBoard[];
  readonly saveBoard: (board: FakeBoard) => void;
  readonly dropBoard: (boardId: string) => void;
  /** Grava o quadro mudado e devolve a versão nova; `undefined` quando ele não existe. */
  readonly changeBoard: (params: BoardChange) => FakeBoard | undefined;
  readonly changeColumn: (params: ColumnChange) => FoundColumn | undefined;
  readonly changeCard: (params: CardChange) => FoundCard | undefined;
  readonly findColumn: (columnId: string) => FoundColumn | undefined;
  readonly findCard: (cardId: string) => FoundCard | undefined;
  readonly onBoard: <T>(params: OnBoardParams<T>) => ApiResult<T>;
  readonly onColumn: <T>(params: OnColumnParams<T>) => ApiResult<T>;
  readonly onCard: <T>(params: OnCardParams<T>) => ApiResult<T>;
}

export function createFakeBoards(): FakeBoards {
  const stored = new Map<string, FakeBoard>();

  function saveBoard(board: FakeBoard) {
    stored.set(board.id, board);
  }

  function findColumn(columnId: string): FoundColumn | undefined {
    for (const board of stored.values()) {
      const column = board.columns.find((item) => item.id === columnId);
      if (column) {
        return { board, column };
      }
    }
    return undefined;
  }

  function findCard(cardId: string): FoundCard | undefined {
    for (const board of stored.values()) {
      for (const column of board.columns) {
        const card = column.cards.find((item) => item.id === cardId);
        if (card) {
          return { board, column, card };
        }
      }
    }
    return undefined;
  }

  return {
    boards: () => [...stored.values()],
    saveBoard,
    dropBoard: (boardId) => {
      stored.delete(boardId);
    },
    changeBoard({ boardId, change }) {
      const board = stored.get(boardId);
      if (!board) {
        return undefined;
      }
      const next = change(board);
      saveBoard(next);
      return next;
    },
    changeColumn({ columnId, change }) {
      const found = findColumn(columnId);
      if (!found) {
        return undefined;
      }
      saveBoard(withColumnChanged({ board: found.board, columnId, change }));
      return findColumn(columnId);
    },
    changeCard({ cardId, change }) {
      const found = findCard(cardId);
      if (!found) {
        return undefined;
      }
      saveBoard(withCardChanged({ board: found.board, cardId, change }));
      return findCard(cardId);
    },
    findColumn,
    findCard,
    onBoard({ boardId, run }) {
      const board = stored.get(boardId);
      return board ? run(board) : refusal(NOT_FOUND);
    },
    onColumn({ columnId, run }) {
      const found = findColumn(columnId);
      return found ? run(found) : refusal(NOT_FOUND);
    },
    onCard({ cardId, run }) {
      const found = findCard(cardId);
      return found ? run(found) : refusal(NOT_FOUND);
    },
  };
}
