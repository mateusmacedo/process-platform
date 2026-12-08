import type { ApiError } from '@/shared/api/api-result';
import type { BoardSummary } from '@/shared/api/board-contract';
import { boardErrorCode, boardErrorMessage } from '@/shared/api/board-errors';

import type { WorkspaceBoard } from '../model/workspace';
import type { BoardCommandStore } from './board-store';
import { createCommandBoardStore } from './command-board-store';
import type { BoardServiceApi } from './intent-acceptance';
import {
  boardRevisionKey,
  createRevisionBook,
  type RevisionBook,
} from './revision-book';
import type {
  BoardCreationOutcome,
  BoardListLoad,
  WorkspaceCommandStore,
} from './workspace-store';

export interface CommandWorkspaceStoreParams {
  readonly api: BoardServiceApi;
  /** O workspace ativo; todo quadro desta porta mora nele. */
  readonly workspaceId: string;
  /** Gera a chave de cada ação que não trouxe a dela; sem ele, `crypto.randomUUID`. */
  readonly newKey?: () => string;
}

/**
 * Páginas da lista lidas no máximo. WHY: a tela mostra a lista inteira no seletor; o teto evita percorrer sem fim uma
 * lista que o serviço continue paginando por engano.
 */
const MAX_LIST_PAGES = 20;

function randomKey(): string {
  return crypto.randomUUID();
}

function toWorkspaceBoard(summary: BoardSummary): WorkspaceBoard {
  return { id: summary.id, name: summary.name };
}

interface ListReading {
  readonly api: BoardServiceApi;
  readonly workspaceId: string;
  readonly revisions: RevisionBook;
}

async function readList(reading: ListReading): Promise<BoardListLoad> {
  const { api, workspaceId, revisions } = reading;
  const boards: WorkspaceBoard[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < MAX_LIST_PAGES; page += 1) {
    const result = await api.board.listBoards({ workspaceId, cursor });
    if (!result.ok) {
      return { kind: 'failed', message: boardErrorMessage(result.error) };
    }
    for (const summary of result.value.items) {
      revisions.note({
        key: boardRevisionKey(summary.id),
        revision: summary.revision,
      });
      boards.push(toWorkspaceBoard(summary));
    }
    if (result.value.nextCursor === null) {
      break;
    }
    cursor = result.value.nextCursor;
  }
  return { kind: 'found', boards };
}

interface RefusalParams extends ListReading {
  readonly boardId: string;
  readonly error: ApiError;
}

/** O motivo da recusa; no `412`, relê o quadro antes, para a próxima tentativa sair com a revisão dele. */
async function refusalAfterReread(params: RefusalParams): Promise<string> {
  const { api, workspaceId, revisions, boardId, error } = params;
  if (boardErrorCode(error) === 'precondition_failed') {
    const fresh = await api.board.viewBoard({ workspaceId, boardId });
    if (fresh.ok) {
      revisions.note({
        key: boardRevisionKey(boardId),
        revision: fresh.value.revision,
      });
    }
  }
  return boardErrorMessage(error);
}

/**
 * Adaptador por comandos da porta dos quadros, sobre as rotas do serviço `board` no workspace ativo. A lista e os
 * quadros abertos dividem o caderno de revisões, porque renomear e configurar o quadro mudam a mesma revisão. No
 * `412` da renomeação e da exclusão, relê o quadro, para a próxima tentativa sair com a revisão dele.
 */
export function createCommandWorkspaceStore(
  params: CommandWorkspaceStoreParams,
): WorkspaceCommandStore {
  const { api, workspaceId } = params;
  const newKey = params.newKey ?? randomKey;
  const revisions = createRevisionBook();
  const boards = new Map<string, BoardCommandStore>();
  const reading: ListReading = { api, workspaceId, revisions };

  return {
    loadList: () => readList(reading),
    async create(draft): Promise<BoardCreationOutcome> {
      const result = await api.board.createBoard({
        workspaceId,
        name: draft.name,
        codePrefix: draft.codePrefix,
        idempotencyKey: draft.idempotencyKey ?? newKey(),
      });
      if (!result.ok) {
        return { kind: 'refused', message: boardErrorMessage(result.error) };
      }
      revisions.note({
        key: boardRevisionKey(result.value.id),
        revision: result.value.revision,
      });
      return { kind: 'created', board: toWorkspaceBoard(result.value) };
    },
    async rename(request) {
      const result = await api.board.changeBoard({
        workspaceId,
        boardId: request.boardId,
        name: request.name,
        revision: revisions.of(boardRevisionKey(request.boardId)),
        idempotencyKey: request.idempotencyKey ?? newKey(),
      });
      if (!result.ok) {
        const { boardId } = request;
        return refusalAfterReread({ ...reading, boardId, error: result.error });
      }
      revisions.note({
        key: boardRevisionKey(result.value.id),
        revision: result.value.revision,
      });
      return null;
    },
    async remove(request) {
      const result = await api.board.removeBoard({
        workspaceId,
        boardId: request.boardId,
        revision: revisions.of(boardRevisionKey(request.boardId)),
        idempotencyKey: request.idempotencyKey ?? newKey(),
      });
      if (!result.ok) {
        const { boardId } = request;
        return refusalAfterReread({ ...reading, boardId, error: result.error });
      }
      boards.delete(request.boardId);
      return null;
    },
    board(boardId) {
      const known = boards.get(boardId);
      if (known) {
        return known;
      }
      const store = createCommandBoardStore({
        api,
        workspaceId,
        boardId,
        revisions,
        newKey,
      });
      boards.set(boardId, store);
      return store;
    },
  };
}
