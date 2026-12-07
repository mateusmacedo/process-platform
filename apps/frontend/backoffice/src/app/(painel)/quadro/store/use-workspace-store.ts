import { useMemo } from 'react';

import { createAccessApi } from '@/shared/api/access-api';
import type { PanelApi } from '@/shared/api/panel-api';

import { createCommandWorkspaceStore } from './command-workspace-store';
import type { WorkspacePeopleApi } from './intent-acceptance';
import type { WorkspaceCommandStore } from './workspace-store';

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
