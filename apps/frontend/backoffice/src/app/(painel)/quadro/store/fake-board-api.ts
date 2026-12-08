import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardCatalogApi } from '@/shared/api/board-catalog-api';
import type { BoardDetails, BoardSummary } from '@/shared/api/board-contract';
import type { BoardLegacyApi } from '@/shared/api/legacy-api';
import { createFakeColumnRoutes } from './fake-board-columns';
import {
  type FakeBoard,
  NOT_FOUND,
  pageOf,
  refusal,
  STALE_REVISION,
} from './fake-board-records';
import { cardTypeOf, columnOf, summaryOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';

/** O quadro e as colunas, sem os catálogos e o campo de transição, que têm rotas próprias. */
export type FakeBoardLayoutApi = Omit<
  BoardApi,
  keyof BoardCatalogApi | keyof BoardLegacyApi
>;

type BoardRoutes = Pick<
  FakeBoardLayoutApi,
  | 'listBoards'
  | 'createBoard'
  | 'viewBoard'
  | 'changeBoard'
  | 'removeBoard'
  | 'chooseDoneColumn'
  | 'chooseRule'
>;

interface ChangedBoardParams {
  readonly world: FakeWorld;
  readonly boardId: string;
  readonly change: (board: FakeBoard) => FakeBoard;
}

/** Grava o quadro mudado com a revisão nova e devolve o resumo dele. */
function changedBoard({
  world,
  boardId,
  change,
}: ChangedBoardParams): ApiResult<BoardSummary> {
  const next = world.changeBoard({
    boardId,
    change: (board) => ({ ...change(board), revision: board.revision + 1 }),
  });
  return next ? succeeded(summaryOf(next)) : refusal(NOT_FOUND);
}

function createBoardRoute(world: FakeWorld): BoardApi['createBoard'] {
  return (creation) =>
    world.handle({
      call: { method: 'createBoard', ...creation },
      run: () => {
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
        world.saveBoard(created);
        return succeeded(summaryOf(created));
      },
    });
}

function viewBoardRoute(world: FakeWorld): BoardApi['viewBoard'] {
  return ({ boardId }) =>
    world.handle({
      call: { method: 'viewBoard' },
      run: () =>
        world.onBoard({
          boardId,
          run: (board) => {
            const details: BoardDetails = {
              ...summaryOf(board),
              columns: board.columns.map(columnOf),
              cardTypes: board.cardTypes.map((type) =>
                cardTypeOf({ board, type }),
              ),
            };
            return succeeded(details);
          },
        }),
    });
}

function changeBoardRoute(world: FakeWorld): BoardApi['changeBoard'] {
  return (change) =>
    world.handle({
      call: { method: 'changeBoard', ...change },
      run: () =>
        world.onBoard({
          boardId: change.boardId,
          run: (board) => {
            if (change.revision !== board.revision) {
              return refusal(STALE_REVISION);
            }
            return changedBoard({
              world,
              boardId: board.id,
              change: (current) => ({
                ...current,
                name: change.name ?? current.name,
                codePrefix: change.codePrefix ?? current.codePrefix,
              }),
            });
          },
        }),
    });
}

function removeBoardRoute(world: FakeWorld): BoardApi['removeBoard'] {
  return (removal) =>
    world.handle({
      call: { method: 'removeBoard', ...removal },
      run: () =>
        world.onBoard({
          boardId: removal.boardId,
          run: (board) => {
            if (summaryOf(board).cardCount > 0) {
              return refusal({ status: 409, code: 'board_has_cards' });
            }
            world.dropBoard(board.id);
            return succeeded(undefined);
          },
        }),
    });
}

function createFakeBoardRoutes(world: FakeWorld): BoardRoutes {
  return {
    listBoards: (listing) =>
      world.handle({
        call: { method: 'listBoards' },
        run: () => {
          const all = world.boards().map(summaryOf);
          return succeeded(
            pageOf({
              items: all,
              cursor: listing.cursor,
              size: world.pageSize(),
            }),
          );
        },
      }),
    createBoard: createBoardRoute(world),
    viewBoard: viewBoardRoute(world),
    changeBoard: changeBoardRoute(world),
    removeBoard: removeBoardRoute(world),
    chooseDoneColumn: (choice) =>
      world.handle({
        call: { method: 'chooseDoneColumn', ...choice },
        run: () =>
          changedBoard({
            world,
            boardId: choice.boardId,
            change: (board) => ({ ...board, doneColumnId: choice.columnId }),
          }),
      }),
    chooseRule: (choice) =>
      world.handle({
        call: { method: 'chooseRule', ...choice },
        run: () =>
          changedBoard({
            world,
            boardId: choice.boardId,
            change: (board) => {
              const others = board.rules.filter((rule) => rule !== choice.rule);
              const rules = choice.enabled ? [...others, choice.rule] : others;
              return { ...board, rules };
            },
          }),
      }),
  };
}

/** As rotas do quadro e das colunas: revisão, coluna com cards, limite de ocupação e as políticas. */
export function createFakeBoardApi(world: FakeWorld): FakeBoardLayoutApi {
  return { ...createFakeBoardRoutes(world), ...createFakeColumnRoutes(world) };
}
