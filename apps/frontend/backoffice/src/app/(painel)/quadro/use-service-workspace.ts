import { useEffect, useEffectEvent, useState } from 'react';

import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';

import { neighborBoard, type WorkspaceBoard } from './model/workspace';
import {
  failedPhase,
  LOADING,
  type LoadPhase,
  READY,
} from './store/load-phase';
import type {
  BoardListLoad,
  WorkspaceCommandStore,
} from './store/workspace-store';
import {
  type BoardRename,
  eraseBoardPreferences,
  type NewBoard,
  type RestoredBoardParams,
  type WorkspaceState,
  withRestoredBoard,
} from './workspace-state';

export interface UseServiceWorkspaceParams {
  /** Os quadros do workspace ativo, no serviço `board`. */
  readonly store: WorkspaceCommandStore;
  /** Id do quadro pedido no endereço, lido depois de montar. */
  readonly readRequestedId: () => string | null;
}

interface ListState {
  readonly phase: LoadPhase;
  readonly boards: readonly WorkspaceBoard[];
  readonly activeId: string;
}

interface ActiveChoice {
  readonly boards: readonly WorkspaceBoard[];
  /** O quadro aberto agora, ou o pedido no endereço. */
  readonly wanted: string | null;
}

/** O quadro que fica aberto: o pedido, se ele está na lista, ou o primeiro; vazio sem nenhum quadro. */
function activeOf(choice: ActiveChoice): string {
  const { boards, wanted } = choice;
  const known = boards.some((board) => board.id === wanted);
  if (wanted !== null && known) {
    return wanted;
  }
  return boards[0]?.id ?? '';
}

/** A lista lida e o quadro que a tela quer aberto. */
interface ListReceipt {
  readonly result: BoardListLoad;
  readonly wanted: string | null;
}

/** A exclusão que o serviço recusou, com o lugar do quadro na lista e o motivo. */
interface FailedRemoval extends RestoredBoardParams {
  readonly reason: string;
}

const LOADING_LIST: ListState = { phase: LOADING, boards: [], activeId: '' };

/**
 * Lista de quadros do workspace ativo no serviço `board`, o quadro aberto e os comandos de criar, renomear, excluir e
 * escolher quadro. A lista pode vir vazia; criar espera o id do serviço, e a recusa aparece em `failure`.
 */
export function useServiceWorkspace(
  params: UseServiceWorkspaceParams,
): WorkspaceState {
  const { store } = params;
  const [list, setList] = useState<ListState>(LOADING_LIST);
  const [failure, setFailure] = useState<string | null>(null);
  const { boards, activeId, phase } = list;
  const loading = phase.kind === 'loading';

  function receive({ result, wanted }: ListReceipt) {
    if (result.kind === 'failed') {
      setList((current) => ({
        ...current,
        phase: failedPhase(result.message),
      }));
      return;
    }
    const activeNow = activeOf({ boards: result.boards, wanted });
    setList({ phase: READY, boards: result.boards, activeId: activeNow });
  }

  const receiveFirst = useEffectEvent((result: BoardListLoad) => {
    receive({ result, wanted: params.readRequestedId() });
  });

  useEffect(() => {
    if (!loading) {
      return;
    }
    let current = true;
    void store.loadList().then((result) => {
      if (current) {
        receiveFirst(result);
      }
    });
    return () => {
      current = false;
    };
  }, [store, loading]);

  useReloadOnFocus({
    enabled: phase.kind === 'ready',
    reload: () => {
      void store.loadList().then((result) => {
        if (result.kind === 'found') {
          receive({ result, wanted: activeId });
        }
      });
    },
  });

  function updateBoards(
    update: (current: readonly WorkspaceBoard[]) => readonly WorkspaceBoard[],
  ) {
    setList((current) => ({ ...current, boards: update(current.boards) }));
  }

  function setActiveId(boardId: string) {
    setList((current) => ({ ...current, activeId: boardId }));
  }

  async function create(board: NewBoard): Promise<string | undefined> {
    const name = board.name.trim();
    if (!name) {
      return undefined;
    }
    const outcome = await store.create({ name, codePrefix: board.keyPrefix });
    if (outcome.kind === 'refused') {
      setFailure(`Não foi possível criar o quadro ${name}. ${outcome.message}`);
      return undefined;
    }
    const created = outcome.board;
    updateBoards((current) => [...current, created]);
    setActiveId(created.id);
    return created.id;
  }

  function rename(change: BoardRename) {
    const previous = boards.find((board) => board.id === change.boardId);
    const name = change.name.trim();
    if (!previous || !name || name === previous.name) {
      return;
    }
    updateBoards((current) =>
      current.map((board) =>
        board.id === change.boardId ? { ...board, name } : board,
      ),
    );
    void store.rename({ boardId: change.boardId, name }).then((reason) => {
      if (reason === null) {
        return;
      }
      updateBoards((current) =>
        current.map((board) =>
          board.id === change.boardId ? previous : board,
        ),
      );
      setFailure(
        `Não foi possível renomear o quadro ${previous.name}. ${reason}`,
      );
    });
  }

  function remove(boardId: string) {
    const index = boards.findIndex((board) => board.id === boardId);
    const removed = boards[index];
    if (!removed) {
      return;
    }
    const next = boards.filter((board) => board.id !== boardId);
    eraseBoardPreferences(boardId);
    updateBoards(() => next);
    const stillOpen = neighborBoard({
      before: boards,
      after: next,
      boardId: activeId,
    });
    setActiveId(stillOpen ?? activeOf({ boards: next, wanted: activeId }));
    void store.remove({ boardId }).then((reason) => {
      if (reason !== null) {
        restoreRemoved({ boards, board: removed, index, reason });
      }
    });
  }

  // WHY: o quadro que o serviço não excluiu continua lá; fora da lista, ele só voltaria a aparecer na próxima leitura.
  function restoreRemoved(failed: FailedRemoval) {
    const { board, index, reason } = failed;
    updateBoards((current) =>
      withRestoredBoard({ boards: current, board, index }),
    );
    setFailure(`Não foi possível excluir o quadro ${board.name}. ${reason}`);
  }

  function select(boardId: string) {
    if (boards.some((board) => board.id === boardId)) {
      setActiveId(boardId);
    }
  }

  return {
    boards,
    activeId,
    loaded: phase.kind === 'ready',
    phase,
    retryLoad: () => setList(LOADING_LIST),
    failure,
    dismissFailure: () => setFailure(null),
    commands: { create, rename, remove, select },
  };
}
