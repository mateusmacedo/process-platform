import type { ApiResult } from './api-result';
import type { ColumnData } from './board-contract';
import { toColumn } from './board-contract-readers';
import {
  boardPath,
  type Command,
  call,
  commandHeaders,
  nothing,
  type OnBoard,
  type OnColumn,
  segment,
} from './board-routes';
import type { HttpClient, HttpRequest } from './http-client';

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

/** As rotas das colunas de um quadro no serviço `board`, cada uma um comando com a chave da intenção. */
export interface BoardColumnApi {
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

/** Escolher um limite grava o limite e se ele barra a entrada; escolher nenhum tira o que havia. */
function wipLimitRequest(choice: WipLimitChoice): HttpRequest {
  const path = `${columnPath(choice)}/wip-limit`;
  if (choice.limit === null) {
    return { method: 'DELETE', path, ...commandHeaders(choice) };
  }
  return {
    method: 'PUT',
    path,
    body: { limit: choice.limit, strict: choice.strict },
    ...commandHeaders(choice),
  };
}

export function createBoardColumnApi(client: HttpClient): BoardColumnApi {
  return {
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
        request: wipLimitRequest(choice),
        read: toColumn,
      }),
  };
}
