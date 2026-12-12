import { useCallback } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

/** As tarefas da caixa lidas até aqui, página a página, e as saídas de cada falha. */
export interface MyTasks extends PagedList<TaskData> {
  readonly tasks: readonly TaskData[];
}

/**
 * A caixa de quem está logado no workspace: as tarefas abertas pelas quais a pessoa responde (`me/tasks`), da que
 * espera há mais tempo para a mais nova. Lê a primeira página ao montar, a seguinte quando a pessoa pede, e de novo
 * quando ela volta para a aba ou depois de cada ação.
 */
export function useMyTasks(workspaceId: string): MyTasks {
  const { tasks: api } = usePanelApi();
  const readPage = useCallback(
    (cursor?: string) =>
      api.listMyTasks({ workspaceId, state: 'open', cursor }),
    [api, workspaceId],
  );
  const list = usePagedList({ readPage, messageOf: taskErrorMessage });
  return { ...list, tasks: list.items };
}
