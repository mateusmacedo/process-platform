import { useCallback } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

/** As tarefas abertas lidas até aqui, página a página, e as saídas de cada falha. */
export interface OpenTasks extends PagedList<TaskData> {
  readonly tasks: readonly TaskData[];
}

export interface UseOpenTasksParams {
  readonly workspaceId: string;
  /** O quadro das tarefas; sem ele, o workspace inteiro. */
  readonly boardId?: string;
}

/**
 * As tarefas abertas do workspace, ou de um quadro, do serviço `task`: a primeira página ao montar, a seguinte quando
 * a pessoa pede, e a releitura quando ela volta para a aba ou depois de cada decisão.
 */
export function useOpenTasks(params: UseOpenTasksParams): OpenTasks {
  const { workspaceId, boardId } = params;
  const { tasks: api } = usePanelApi();
  const readPage = useCallback(
    (cursor?: string) =>
      api.listTasks({ workspaceId, boardId, state: 'open', cursor }),
    [api, workspaceId, boardId],
  );
  const list = usePagedList({ readPage, messageOf: taskErrorMessage });
  return { ...list, tasks: list.items };
}
