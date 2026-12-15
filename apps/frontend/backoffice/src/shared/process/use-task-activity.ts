import { useCallback } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { usePagedList } from '@/shared/hooks/use-paged-list';

export interface UseTaskActivityParams {
  readonly workspaceId: string;
  readonly taskId: string;
}

/** O histórico da tarefa lido do serviço `task`, do registro mais recente ao mais antigo, 20 por página. */
export function useTaskActivity({
  workspaceId,
  taskId,
}: Readonly<UseTaskActivityParams>) {
  const { tasks: api } = usePanelApi();
  const readPage = useCallback(
    (cursor?: string) => api.listActivity({ workspaceId, taskId, cursor }),
    [api, workspaceId, taskId],
  );
  return usePagedList({ readPage, messageOf: taskErrorMessage });
}
