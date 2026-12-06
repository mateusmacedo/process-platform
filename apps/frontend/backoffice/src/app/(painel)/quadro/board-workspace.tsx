'use client';

import { useOptionalSession } from '@/core/session/session-context';
import { usePanelApi } from '@/shared/api/panel-api-context';

import { KanbanBoard } from './kanban-board';
import type { BoardLabel, BoardLane } from './model/board';
import {
  boardStorageKey,
  DEFAULT_BOARD_ID,
  validBoardName,
} from './model/workspace';
import { RelationsProvider, useRelatedBoards } from './relations-scope';
import { ServiceBoardWorkspace } from './service-board-workspace';
import type { WorkspacePeopleApi } from './store/intent-acceptance';
import { useWorkspaceStore } from './store/use-workspace-store';
import { readRequestedBoard } from './use-board-address';
import { NEW_BOARD_LANES, useWorkspace } from './use-workspace';
import { WorkspaceFrame } from './workspace-frame';

export interface BoardWorkspaceProps {
  /** Conteúdo inicial do quadro principal no navegador; os quadros novos começam com colunas vazias. */
  readonly sampleLanes: readonly BoardLane[];
  readonly sampleLabels?: readonly BoardLabel[];
  /** As pessoas do espaço, que dão nome a quem age no quadro do serviço; sem ela, as do `access` do painel. */
  readonly people?: WorkspacePeopleApi;
}

/**
 * Vários quadros, cada um com o próprio conteúdo e configuração: escolher, criar e excluir. Com a API do painel
 * ligada, os quadros vivem no serviço `board`, no workspace ativo; sem ela, no navegador.
 */
export function BoardWorkspace(props: Readonly<BoardWorkspaceProps>) {
  const api = usePanelApi();
  if (api) {
    return <ServiceBoardWorkspace api={api} people={props.people} />;
  }
  return <BrowserBoardWorkspace {...props} />;
}

/** Os quadros guardados no navegador, com o quadro principal de exemplo. */
function BrowserBoardWorkspace({
  sampleLanes,
  sampleLabels,
}: Readonly<BoardWorkspaceProps>) {
  const author = useOptionalSession()?.user?.displayName;
  const store = useWorkspaceStore();
  const related = useRelatedBoards();
  const workspace = useWorkspace({
    store,
    readRequestedId: readRequestedBoard,
  });
  const { boards, commands } = workspace;

  return (
    <WorkspaceFrame
      workspace={workspace}
      canCreate
      renderBoard={(active) => {
        const isMainBoard = active.id === DEFAULT_BOARD_ID;
        return (
          <RelationsProvider
            scope={{
              boardId: active.id,
              boardName: active.name,
              otherBoards: boards.filter((board) => board.id !== active.id),
              related,
            }}
          >
            <KanbanBoard
              key={active.id}
              boardId={active.id}
              initialLanes={isMainBoard ? sampleLanes : NEW_BOARD_LANES}
              initialLabels={isMainBoard ? sampleLabels : undefined}
              storageKey={boardStorageKey(active.id)}
              store={store.board(active.id)}
              author={author}
              settings={{
                name: active.name,
                validateName: (name) =>
                  validBoardName({ boards, name, boardId: active.id }),
                onRename: (name) =>
                  commands.rename({ boardId: active.id, name }),
              }}
            />
          </RelationsProvider>
        );
      }}
    />
  );
}
