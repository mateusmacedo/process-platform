import { useCallback, useMemo } from 'react';

import type { ApiResult } from '@/shared/api/api-result';
import type { Page } from '@/shared/api/board-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { MyTasksListing, TaskApi } from '@/shared/api/task-api';
import type { TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

/** As tarefas da caixa lidas até aqui, página a página, e as saídas de cada falha. */
export interface MyTasks extends PagedList<TaskData> {
  readonly tasks: readonly TaskData[];
}

interface FilledPageParams {
  readonly api: TaskApi;
  readonly listing: MyTasksListing;
}

/**
 * A página do cursor pedido ou, enquanto ela vier vazia, a seguinte.
 *
 * WHY: a caixa de quem chega às tarefas por vários candidatos pode vir com uma página vazia no meio; mostrada assim, a
 * tela diria que não há tarefa para a pessoa.
 */
async function readFilledPage({
  api,
  listing,
}: FilledPageParams): Promise<ApiResult<Page<TaskData>>> {
  let result = await api.listMyTasks(listing);
  while (
    result.ok &&
    result.value.items.length === 0 &&
    result.value.nextCursor !== null
  ) {
    const cursor = result.value.nextCursor;
    result = await api.listMyTasks({ ...listing, cursor });
  }
  return result;
}

/**
 * As tarefas sem repetir, no lugar da primeira vez e com o que a última leitura trouxe.
 *
 * WHY: quem ganha um papel ou um agrupamento entre duas páginas recebe de novo, na seguinte, uma tarefa que já veio.
 */
function withoutRepeats(items: readonly TaskData[]): readonly TaskData[] {
  const byId = new Map<string, TaskData>();
  for (const task of items) {
    byId.set(task.taskId, task);
  }
  return [...byId.values()];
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
      readFilledPage({ api, listing: { workspaceId, state: 'open', cursor } }),
    [api, workspaceId],
  );
  const list = usePagedList({ readPage, messageOf: taskErrorMessage });
  const tasks = useMemo(() => withoutRepeats(list.items), [list.items]);
  return { ...list, tasks };
}
