import { useState } from 'react';

import { NO_TASK_FILTER, type TaskFilter } from '@/shared/process/board-tasks';
import { isRecord } from '@/shared/process/stored-values';

/** Onde a caixa de tarefas guarda, neste navegador, o filtro escolhido. */
export const TASK_FILTER_STORAGE_KEY = 'backoffice:processos:tarefas:filtro:v1';

/** O filtro gravado; o que falta, ou vem fora do formato, vale como "sem filtro". */
function readStored(): TaskFilter {
  try {
    const raw = window.localStorage.getItem(TASK_FILTER_STORAGE_KEY);
    const data: unknown = raw === null ? null : JSON.parse(raw);
    if (!isRecord(data)) {
      return NO_TASK_FILTER;
    }
    return {
      role: typeof data.role === 'string' ? data.role : '',
      assignee: typeof data.assignee === 'string' ? data.assignee : '',
      overdueOnly: data.overdueOnly === true,
    };
  } catch {
    // WHY: armazenamento bloqueado ou texto estragado é o mesmo que não ter filtro gravado.
    return NO_TASK_FILTER;
  }
}

function store(filter: TaskFilter): void {
  try {
    window.localStorage.setItem(
      TASK_FILTER_STORAGE_KEY,
      JSON.stringify(filter),
    );
  } catch {
    // WHY: sem poder gravar, o filtro vale só enquanto a página estiver aberta.
  }
}

export interface TaskFilterAccess {
  readonly filter: TaskFilter;
  readonly change: (patch: Partial<TaskFilter>) => void;
}

/**
 * O filtro da caixa de tarefas, lembrado neste navegador. NOTE: só é usado depois de a lista carregar, no navegador,
 * por isso lê o armazenamento já na primeira renderização.
 */
export function useTaskFilter(): TaskFilterAccess {
  const [filter, setFilter] = useState<TaskFilter>(readStored);

  function change(patch: Partial<TaskFilter>) {
    const next = { ...filter, ...patch };
    setFilter(next);
    store(next);
  }

  return { filter, change };
}
