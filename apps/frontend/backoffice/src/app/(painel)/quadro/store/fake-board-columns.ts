import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardColumnApi } from '@/shared/api/board-column-api';
import type { ColumnData } from '@/shared/api/board-contract';

import {
  activeCards,
  type FakeColumn,
  NOT_FOUND,
  refusal,
  STALE_REVISION,
} from './fake-board-records';
import { columnOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';

interface ChangedColumnParams {
  readonly world: FakeWorld;
  readonly columnId: string;
  readonly change: (column: FakeColumn) => FakeColumn;
}

/** Grava a coluna mudada com a revisão nova e a devolve. */
function changedColumn({
  world,
  columnId,
  change,
}: ChangedColumnParams): ApiResult<ColumnData> {
  const found = world.changeColumn({
    columnId,
    change: (column) => ({ ...change(column), revision: column.revision + 1 }),
  });
  return found ? succeeded(columnOf(found.column)) : refusal(NOT_FOUND);
}

function addColumnRoute(world: FakeWorld): BoardColumnApi['addColumn'] {
  return (creation) =>
    world.handle({
      call: { method: 'addColumn', ...creation },
      run: () =>
        world.onBoard({
          boardId: creation.boardId,
          run: (board) => {
            const column: FakeColumn = {
              id: world.nextId('c'),
              name: creation.name,
              wip: null,
              hidden: false,
              locked: false,
              revision: 1,
              cards: [],
            };
            world.saveBoard({ ...board, columns: [...board.columns, column] });
            return succeeded(columnOf(column));
          },
        }),
    });
}

function renameColumnRoute(world: FakeWorld): BoardColumnApi['renameColumn'] {
  return (rename) =>
    world.handle({
      call: { method: 'renameColumn', ...rename },
      run: () =>
        world.onColumn({
          columnId: rename.columnId,
          run: ({ column }) => {
            if (rename.revision !== column.revision) {
              return refusal(STALE_REVISION);
            }
            return changedColumn({
              world,
              columnId: column.id,
              change: (current) => ({ ...current, name: rename.name }),
            });
          },
        }),
    });
}

function removeColumnRoute(world: FakeWorld): BoardColumnApi['removeColumn'] {
  return (removal) =>
    world.handle({
      call: { method: 'removeColumn', ...removal },
      run: () =>
        world.onColumn({
          columnId: removal.columnId,
          run: ({ board, column }) => {
            if (activeCards(column).length > 0) {
              return refusal({ status: 409, code: 'column_has_cards' });
            }
            const columns = board.columns.filter(
              (item) => item.id !== column.id,
            );
            world.saveBoard({ ...board, columns });
            return succeeded(undefined);
          },
        }),
    });
}

function moveColumnRoute(world: FakeWorld): BoardColumnApi['moveColumn'] {
  return (move) =>
    world.handle({
      call: { method: 'moveColumn', ...move },
      run: () =>
        world.onColumn({
          columnId: move.columnId,
          run: ({ board, column }) => {
            const columns = board.columns.filter(
              (item) => item.id !== column.id,
            );
            columns.splice(move.index, 0, column);
            world.saveBoard({ ...board, columns });
            return changedColumn({
              world,
              columnId: column.id,
              change: (current) => current,
            });
          },
        }),
    });
}

function chooseWipLimitRoute(
  world: FakeWorld,
): BoardColumnApi['chooseWipLimit'] {
  return (choice) =>
    world.handle({
      call: { method: 'chooseWipLimit', ...choice },
      run: () =>
        world.onColumn({
          columnId: choice.columnId,
          run: ({ column }) => {
            const occupancy = activeCards(column).length;
            if (choice.limit !== null && choice.limit < occupancy) {
              return refusal({
                status: 409,
                code: 'column_wip_below_occupancy',
              });
            }
            const wip =
              choice.limit === null
                ? null
                : { limit: choice.limit, strict: choice.strict };
            return changedColumn({
              world,
              columnId: column.id,
              change: (current) => ({ ...current, wip }),
            });
          },
        }),
    });
}

/** As rotas das colunas: nome, lugar, visibilidade, trava e limite de ocupação. */
export function createFakeColumnRoutes(world: FakeWorld): BoardColumnApi {
  return {
    addColumn: addColumnRoute(world),
    renameColumn: renameColumnRoute(world),
    removeColumn: removeColumnRoute(world),
    moveColumn: moveColumnRoute(world),
    showColumn: (visibility) =>
      world.handle({
        call: { method: 'showColumn', ...visibility },
        run: () =>
          changedColumn({
            world,
            columnId: visibility.columnId,
            change: (column) => ({ ...column, hidden: visibility.hidden }),
          }),
      }),
    lockColumn: (lock) =>
      world.handle({
        call: { method: 'lockColumn', ...lock },
        run: () =>
          changedColumn({
            world,
            columnId: lock.columnId,
            change: (column) => ({ ...column, locked: lock.locked }),
          }),
      }),
    chooseWipLimit: chooseWipLimitRoute(world),
  };
}
