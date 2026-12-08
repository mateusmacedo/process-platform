import type { ApiResult } from './api-result';
import {
  type BoardCatalogApi,
  createBoardCatalogApi,
} from './board-catalog-api';
import { type BoardColumnApi, createBoardColumnApi } from './board-column-api';
import type {
  BoardDetails,
  BoardRuleName,
  BoardSummary,
  Page,
} from './board-contract';
import {
  toBoardDetails,
  toBoardSummary,
  toPage,
} from './board-contract-readers';
import {
  boardPath,
  type Command,
  call,
  commandHeaders,
  type InWorkspace,
  nothing,
  type OnBoard,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient, HttpRequest } from './http-client';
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

/**
 * As rotas do quadro e das colunas no serviço `board`, pelo BFF, na própria origem (`/panel-api/v1/workspaces/{ws}`):
 * cada ação é um comando com a chave da intenção. Os catálogos e o campo de transição têm interface própria.
 */
export interface BoardApi
  extends BoardCatalogApi,
    BoardLegacyApi,
    BoardColumnApi {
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
}

function boardsListPath(listing: BoardsListing): string {
  const query = new URLSearchParams();
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: `${workspacePath(listing)}/boards`, query });
}

function readBoardsPage(body: unknown): Page<BoardSummary> | null {
  return toPage({ value: body, read: toBoardSummary });
}

/** Escolher a coluna de conclusão grava a coluna; escolher nenhuma tira a que havia. */
function doneColumnRequest(choice: DoneColumnChoice): HttpRequest {
  const path = `${boardPath(choice)}/done-column`;
  if (choice.columnId === null) {
    return { method: 'DELETE', path, ...commandHeaders(choice) };
  }
  return {
    method: 'PUT',
    path,
    body: { columnId: choice.columnId },
    ...commandHeaders(choice),
  };
}

/** O cliente do quadro e das colunas sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createBoardApi(client: HttpClient): BoardApi {
  return {
    ...createBoardCatalogApi(client),
    ...createBoardLegacyApi(client),
    ...createBoardColumnApi(client),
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
        request: doneColumnRequest(choice),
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
  };
}
