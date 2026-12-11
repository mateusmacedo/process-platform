import { useState } from 'react';

import { isRecord } from '@/shared/process/stored-values';

/**
 * Onde a tela de tarefas guarda, neste navegador, o filtro escolhido.
 *
 * NOTE: a versão 2 é o filtro por quadro; o da versão 1 (papel, responsável e atrasadas) não vale mais, porque a
 * tarefa do serviço não traz papel nem prazo.
 */
export const TASK_FILTER_STORAGE_KEY = 'backoffice:processos:tarefas:filtro:v2';

/** O que a pessoa escolheu ver na tela de tarefas. */
export interface TaskFilter {
  /** O quadro das tarefas; vazio, todos. */
  readonly boardId: string;
}

export const NO_TASK_FILTER: TaskFilter = { boardId: '' };

/**
 * O filtro gravado; o que falta, ou vem fora do formato, vale como "sem filtro".
 *
 * WHY: armazenamento bloqueado ou texto estragado é o mesmo que não ter filtro gravado.
 */
function readStored(): TaskFilter {
  try {
    const raw = window.localStorage.getItem(TASK_FILTER_STORAGE_KEY);
    const data: unknown = raw === null ? null : JSON.parse(raw);
    if (!isRecord(data) || typeof data.boardId !== 'string') {
      return NO_TASK_FILTER;
    }
    return { boardId: data.boardId };
  } catch {
    return NO_TASK_FILTER;
  }
}

// WHY: sem poder gravar, o filtro vale só enquanto a página estiver aberta.
function store(filter: TaskFilter): void {
  try {
    window.localStorage.setItem(
      TASK_FILTER_STORAGE_KEY,
      JSON.stringify(filter),
    );
  } catch {}
}

export interface TaskFilterAccess {
  readonly filter: TaskFilter;
  readonly change: (filter: TaskFilter) => void;
}

/**
 * O filtro da tela de tarefas, lembrado neste navegador. NOTE: a tela só monta no navegador, depois da sessão, por
 * isso lê o armazenamento já na primeira renderização.
 */
export function useTaskFilter(): TaskFilterAccess {
  const [filter, setFilter] = useState<TaskFilter>(readStored);

  function change(next: TaskFilter) {
    setFilter(next);
    store(next);
  }

  return { filter, change };
}
