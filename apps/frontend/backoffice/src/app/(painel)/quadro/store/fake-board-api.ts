import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardCatalogApi } from '@/shared/api/board-catalog-api';
import type {
  BoardDetails,
  BoardSummary,
  ColumnData,
} from '@/shared/api/board-contract';
import type { BoardLegacyApi } from '@/shared/api/legacy-api';

import {
  activeCards,
  cardTypeOf,
  columnOf,
  type FakeBoard,
  type FakeColumn,
  pageOf,
  refusal,
  summaryOf,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';

/** O quadro e as colunas, sem os catálogos e o campo de transição, que têm rotas próprias. */
export type FakeBoardLayoutApi = Omit<
  BoardApi,
  keyof BoardCatalogApi | keyof BoardLegacyApi
>;

function changedBoard(board: FakeBoard): ApiResult<BoardSummary> {
  board.revision += 1;
  return succeeded(summaryOf(board));
}

function changedColumn(column: FakeColumn): ApiResult<ColumnData> {
  column.revision += 1;
  return succeeded(columnOf(column));
}

/** As rotas do quadro e das colunas: revisão, coluna com cards, limite de ocupação e as políticas. */
export function createFakeBoardApi(world: FakeWorld): FakeBoardLayoutApi {
  const { handle, onBoard, onColumn } = world;
  return {
    listBoards: (listing) =>
      handle({ method: 'listBoards' }, () => {
        const all = [...world.boards.values()].map(summaryOf);
        return succeeded(pageOf(all, listing.cursor, world.settings.pageSize));
      }),
    createBoard: (creation) =>
      handle({ method: 'createBoard', ...creation }, () => {
        const created: FakeBoard = {
          id: world.nextId('b'),
          name: creation.name,
          codePrefix: creation.codePrefix ?? 'QD',
          rules: [],
          doneColumnId: null,
          labels: [],
          cardTypes: [],
          legacyBindings: null,
          revision: 1,
          columns: [],
        };
        world.boards.set(created.id, created);
        return succeeded(summaryOf(created));
      }),
    viewBoard: ({ boardId }) =>
      handle({ method: 'viewBoard' }, () =>
        onBoard(boardId, (found) => {
          const details: BoardDetails = {
            ...summaryOf(found),
            columns: found.columns.map(columnOf),
            cardTypes: found.cardTypes.map((type) => cardTypeOf(found, type)),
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
          world.boards.delete(found.id);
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
            id: world.nextId('c'),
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
        onColumn(rename.columnId, ({ column }) => {
          if (rename.revision !== column.revision) {
            return refusal(412, 'precondition_failed');
          }
          column.name = rename.name;
          return changedColumn(column);
        }),
      ),
    removeColumn: (removal) =>
      handle({ method: 'removeColumn', ...removal }, () =>
        onColumn(removal.columnId, ({ board, column }) => {
          if (activeCards(column).length > 0) {
            return refusal(409, 'column_has_cards');
          }
          board.columns = board.columns.filter((item) => item !== column);
          return succeeded(undefined);
        }),
      ),
    moveColumn: (move) =>
      handle({ method: 'moveColumn', ...move }, () =>
        onColumn(move.columnId, ({ board, column }) => {
          const others = board.columns.filter((item) => item !== column);
          others.splice(move.index, 0, column);
          board.columns = others;
          return changedColumn(column);
        }),
      ),
    showColumn: (visibility) =>
      handle({ method: 'showColumn', ...visibility }, () =>
        onColumn(visibility.columnId, ({ column }) => {
          column.hidden = visibility.hidden;
          return changedColumn(column);
        }),
      ),
    lockColumn: (lock) =>
      handle({ method: 'lockColumn', ...lock }, () =>
        onColumn(lock.columnId, ({ column }) => {
          column.locked = lock.locked;
          return changedColumn(column);
        }),
      ),
    chooseWipLimit: (choice) =>
      handle({ method: 'chooseWipLimit', ...choice }, () =>
        onColumn(choice.columnId, ({ column }) => {
          const occupancy = activeCards(column).length;
          if (choice.limit !== null && choice.limit < occupancy) {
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
}
