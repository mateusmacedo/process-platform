import { useCallback } from 'react';

import type { ConnectionData } from '@/shared/api/connection-contract';
import { connectionErrorMessage } from '@/shared/api/connection-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

/** As conexões do workspace no serviço `process`, página a página. */
export function useConnectionList(
  workspaceId: string,
): PagedList<ConnectionData> {
  const { connections: api } = usePanelApi();
  const readPage = useCallback(
    (cursor?: string) => api.listConnections({ workspaceId, cursor }),
    [api, workspaceId],
  );
  return usePagedList({ readPage, messageOf: connectionErrorMessage });
}
