import type { ApiResult } from './api-result';
import {
  type BoardCatalogApi,
  createBoardCatalogApi,
} from './board-catalog-api';
import {
  type BoardDetails,
  type BoardRuleName,
  type BoardSummary,
  type ColumnData,
  type Page,
  toBoardDetails,
  toBoardSummary,
  toColumn,
  toPage,
} from './board-contract';
import {
  boardPath,
  type Command,
  call,
  commandHeaders,
  type InWorkspace,
  nothing,
  type OnBoard,
  type OnColumn,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient } from './http-client';
import { type BoardLegacyApi, createBoardLegacyApi } from './legacy-api';

export interface BoardsListing extends InWorkspace {
  readonly cursor?: string;
}

export interface BoardCreation extends InWorkspace, Command {
  readonly name: string;
  readonly codePrefix?: string;
}

export interface BoardChange extends OnBoard, Command {
  readonly name?: string;
  readonly codePrefix?: string;
}

export interface BoardRemoval extends OnBoard, Command {}

export interface DoneColumnChoice extends OnBoard, Command {
  /** Coluna que conta como concluída; `null` tira. */
  readonly columnId: string | null;
}

export interface RuleChoice extends OnBoard, Command {
  readonly rule: BoardRuleName;
  readonly enabled: boolean;
}

export interface ColumnCreation extends OnBoard, Command {
  readonly name: string;
}

export interface ColumnRename extends OnColumn, Command {
  readonly name: string;
}

export interface ColumnRemoval extends OnColumn, Command {}

export interface ColumnMove extends OnColumn, Command {
  /** Posição nova da coluna, a partir de zero. */
  readonly index: number;
}

export interface ColumnVisibility extends OnColumn, Command {
  readonly hidden: boolean;
}

export interface ColumnLock extends OnColumn, Command {
  readonly locked: boolean;
}

export interface WipLimitChoice extends OnColumn, Command {
  /** Limite de cartões; `null` tira o limite. */
  readonly limit: number | null;
  readonly strict: boolean;
}

/**
 * As rotas do quadro e das colunas no serviço `board`, pelo BFF, na própria origem (`/panel-api/v1/workspaces/{ws}`):
 * cada ação é um comando com a chave da intenção. Os catálogos e o campo de transição têm interface própria.
 */
export interface BoardApi extends BoardCatalogApi, BoardLegacyApi {
  readonly listBoards: (
    listing: BoardsListing,
  ) => Promise<ApiResult<Page<BoardSummary>>>;
  readonly createBoard: (
    creation: BoardCreation,
  ) => Promise<ApiResult<BoardSummary>>;
  readonly viewBoard: (board: OnBoard) => Promise<ApiResult<BoardDetails>>;
  readonly changeBoard: (
    change: BoardChange,
  ) => Promise<ApiResult<BoardSummary>>;
  readonly removeBoard: (removal: BoardRemoval) => Promise<ApiResult<void>>;
  readonly chooseDoneColumn: (
    choice: DoneColumnChoice,
  ) => Promise<ApiResult<BoardSummary>>;
  readonly chooseRule: (choice: RuleChoice) => Promise<ApiResult<BoardSummary>>;
  readonly addColumn: (
    creation: ColumnCreation,
  ) => Promise<ApiResult<ColumnData>>;
  readonly renameColumn: (
    rename: ColumnRename,
  ) => Promise<ApiResult<ColumnData>>;
  readonly removeColumn: (removal: ColumnRemoval) => Promise<ApiResult<void>>;
  readonly moveColumn: (move: ColumnMove) => Promise<ApiResult<ColumnData>>;
  readonly showColumn: (
    visibility: ColumnVisibility,
  ) => Promise<ApiResult<ColumnData>>;
  readonly lockColumn: (lock: ColumnLock) => Promise<ApiResult<ColumnData>>;
  readonly chooseWipLimit: (
    choice: WipLimitChoice,
  ) => Promise<ApiResult<ColumnData>>;
}

function columnPath(on: OnColumn): string {
  return `${boardPath(on)}/columns/${segment(on.columnId)}`;
}

function boardsListPath(listing: BoardsListing): string {
  const query = new URLSearchParams();
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery(`${workspacePath(listing)}/boards`, query);
}

function readBoardsPage(body: unknown): Page<BoardSummary> | null {
  return toPage(body, toBoardSummary);
}

/** O cliente do quadro e das colunas sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createBoardApi(client: HttpClient): BoardApi {
  return {
    ...createBoardCatalogApi(client),
    ...createBoardLegacyApi(client),
    listBoards: (listing) =>
      call({
        client,
        request: { method: 'GET', path: boardsListPath(listing) },
        read: readBoardsPage,
      }),
    createBoard: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${workspacePath(creation)}/boards`,
          body: { name: creation.name, codePrefix: creation.codePrefix },
          ...commandHeaders(creation),
        },
        read: toBoardSummary,
      }),
    viewBoard: (board) =>
      call({
        client,
        request: { method: 'GET', path: boardPath(board) },
        read: toBoardDetails,
      }),
    changeBoard: (change) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: boardPath(change),
          body: { name: change.name, codePrefix: change.codePrefix },
          ...commandHeaders(change),
        },
        read: toBoardSummary,
      }),
    removeBoard: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: boardPath(removal),
          ...commandHeaders(removal),
        },
        read: nothing,
      }),
    chooseDoneColumn: (choice) =>
      call({
        client,
        request:
          choice.columnId === null
            ? {
                method: 'DELETE',
                path: `${boardPath(choice)}/done-column`,
                ...commandHeaders(choice),
              }
            : {
                method: 'PUT',
                path: `${boardPath(choice)}/done-column`,
                body: { columnId: choice.columnId },
                ...commandHeaders(choice),
              },
        read: toBoardSummary,
      }),
    chooseRule: (choice) =>
      call({
        client,
        request: {
          method: choice.enabled ? 'PUT' : 'DELETE',
          path: `${boardPath(choice)}/rules/${segment(choice.rule)}`,
          ...commandHeaders(choice),
        },
        read: toBoardSummary,
      }),
    addColumn: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${boardPath(creation)}/columns`,
          body: { name: creation.name },
          ...commandHeaders(creation),
        },
        read: toColumn,
      }),
    renameColumn: (rename) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: columnPath(rename),
          body: { name: rename.name },
          ...commandHeaders(rename),
        },
        read: toColumn,
      }),
    removeColumn: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: columnPath(removal),
          ...commandHeaders(removal),
        },
        read: nothing,
      }),
    moveColumn: (move) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${columnPath(move)}/moves`,
          body: { index: move.index },
          ...commandHeaders(move),
        },
        read: toColumn,
      }),
    showColumn: (visibility) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${columnPath(visibility)}/${visibility.hidden ? 'hide' : 'show'}`,
          ...commandHeaders(visibility),
        },
        read: toColumn,
      }),
    lockColumn: (lock) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${columnPath(lock)}/${lock.locked ? 'lock' : 'unlock'}`,
          ...commandHeaders(lock),
        },
        read: toColumn,
      }),
    chooseWipLimit: (choice) =>
      call({
        client,
        request:
          choice.limit === null
            ? {
                method: 'DELETE',
                path: `${columnPath(choice)}/wip-limit`,
                ...commandHeaders(choice),
              }
            : {
                method: 'PUT',
                path: `${columnPath(choice)}/wip-limit`,
                body: { limit: choice.limit, strict: choice.strict },
                ...commandHeaders(choice),
              },
        read: toColumn,
      }),
  };
}
