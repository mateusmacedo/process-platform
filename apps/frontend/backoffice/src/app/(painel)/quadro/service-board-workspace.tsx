'use client';

import { useOptionalSession } from '@/core/session/session-context';
import type { PanelApi } from '@/shared/api/panel-api';

import { boardStorageKey, validBoardName } from './model/workspace';
import { RelationsProvider, useServiceRelatedBoards } from './relations-scope';
import { ServiceKanbanBoard } from './service-kanban-board';
import type { WorkspacePeopleApi } from './store/intent-acceptance';
import { useCommandWorkspaceStore } from './store/use-workspace-store';
import { readRequestedBoard } from './use-board-address';
import { useServiceWorkspace } from './use-service-workspace';
import { WorkspaceFrame } from './workspace-frame';

const CREATE_PERMISSION = 'boards:create';

export interface ServiceBoardWorkspaceProps {
  readonly api: PanelApi;
  /** As pessoas do espaço; sem ela, as do `access` do painel. */
  readonly people?: WorkspacePeopleApi;
}

/** Os quadros do workspace ativo no serviço `board`; trocar de workspace recomeça a leitura. */
export function ServiceBoardWorkspace({
  api,
  people,
}: Readonly<ServiceBoardWorkspaceProps>) {
  const session = useOptionalSession();
  const workspaceId = session?.activeWorkspace?.id;
  const canCreate =
    session?.platformAdmin === true ||
    session?.permissions.has(CREATE_PERMISSION) === true;

  if (!workspaceId) {
    return (
      <output className="d-block text-body-secondary py-5 mb-3 text-center">
        Escolha um espaço de trabalho para ver os quadros.
      </output>
    );
  }
  return (
    <WorkspaceBoards
      key={workspaceId}
      api={api}
      people={people}
      workspaceId={workspaceId}
      canCreate={canCreate}
      author={session?.user?.displayName}
    />
  );
}

interface WorkspaceBoardsProps extends ServiceBoardWorkspaceProps {
  readonly workspaceId: string;
  readonly canCreate: boolean;
  /** Nome de quem age nos processos dos cards. */
  readonly author?: string;
}

function WorkspaceBoards({
  api,
  people,
  workspaceId,
  canCreate,
  author,
}: Readonly<WorkspaceBoardsProps>) {
  const store = useCommandWorkspaceStore({ api, people, workspaceId });
  const related = useServiceRelatedBoards({ api, workspaceId });
  const workspace = useServiceWorkspace({
    store,
    readRequestedId: readRequestedBoard,
  });
  const { boards, commands } = workspace;

  return (
    <WorkspaceFrame
      workspace={workspace}
      canCreate={canCreate}
      renderBoard={(active) => (
        <RelationsProvider
          scope={{
            boardId: active.id,
            boardName: active.name,
            otherBoards: boards.filter((board) => board.id !== active.id),
            related,
          }}
        >
          <ServiceKanbanBoard
            key={active.id}
            boardId={active.id}
            store={store.board(active.id)}
            storageKey={boardStorageKey(active.id)}
            author={author}
            settings={{
              name: active.name,
              validateName: (name) =>
                validBoardName({ boards, name, boardId: active.id }),
              onRename: (name) => commands.rename({ boardId: active.id, name }),
            }}
          />
        </RelationsProvider>
      )}
    />
  );
}
