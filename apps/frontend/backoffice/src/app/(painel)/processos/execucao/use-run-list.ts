import { useCallback } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { RunData, RunLifecycle } from '@/shared/api/run-contract';
import { runErrorMessage } from '@/shared/api/run-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

export interface UseRunListParams {
  readonly workspaceId: string;
  /** O ciclo de vida das execuções; sem ele, todas. */
  readonly state?: RunLifecycle;
}

/** As execuções do workspace no serviço `run`, página a página, filtradas pelo ciclo de vida no serviço. */
export function useRunList(params: UseRunListParams): PagedList<RunData> {
  const { workspaceId, state } = params;
  const { runs: api } = usePanelApi();
  const readPage = useCallback(
    (cursor?: string) => api.listRuns({ workspaceId, state, cursor }),
    [api, workspaceId, state],
  );
  return usePagedList({ readPage, messageOf: runErrorMessage });
}
