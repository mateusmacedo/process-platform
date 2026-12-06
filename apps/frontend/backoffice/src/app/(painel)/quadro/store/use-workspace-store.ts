import { useMemo, useState } from 'react';

import { createAccessApi } from '@/shared/api/access-api';
import type { PanelApi } from '@/shared/api/panel-api';

import { createBrowserWorkspaceStore } from './browser-workspace-store';
import { createCommandWorkspaceStore } from './command-workspace-store';
import type { WorkspacePeopleApi } from './intent-acceptance';
import type { WorkspaceCommandStore, WorkspaceStore } from './workspace-store';

/** Os quadros guardados no navegador, com a API do painel desligada; o mesmo armazenamento vale enquanto a tela existir. */
export function useWorkspaceStore(): WorkspaceStore {
  const [store] = useState<WorkspaceStore>(createBrowserWorkspaceStore);
  return store;
}

export interface UseCommandWorkspaceStoreParams {
  readonly api: Pick<PanelApi, 'board' | 'cards'>;
  /** As pessoas do espaço; sem ela, as do `access` do painel. */
  readonly people?: WorkspacePeopleApi;
  readonly workspaceId: string;
}

/** Os quadros do workspace no serviço `board`; trocar de workspace troca o armazenamento. */
export function useCommandWorkspaceStore(
  params: UseCommandWorkspaceStoreParams,
): WorkspaceCommandStore {
  const { api, people, workspaceId } = params;
  return useMemo(
    () =>
      createCommandWorkspaceStore({
        api: {
          board: api.board,
          cards: api.cards,
          people: people ?? createAccessApi(),
        },
        workspaceId,
      }),
    [api.board, api.cards, people, workspaceId],
  );
}
