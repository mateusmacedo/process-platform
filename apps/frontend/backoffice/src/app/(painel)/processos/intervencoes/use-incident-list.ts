import { useCallback } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import { runErrorMessage } from '@/shared/api/run-errors';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

/** Os incidentes abertos do workspace no serviço `run`, página a página. */
export function useIncidentList(workspaceId: string): PagedList<IncidentData> {
  const { runs: api } = usePanelApi();
  const readPage = useCallback(
    (cursor?: string) =>
      api.listIncidents({ workspaceId, state: 'open', cursor }),
    [api, workspaceId],
  );
  return usePagedList({ readPage, messageOf: runErrorMessage });
}
