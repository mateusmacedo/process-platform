import { CButton, CSpinner } from '@coreui/react';
import { useState } from 'react';

import type { TaskData } from '@/shared/api/task-contract';
import { priorityText } from '@/shared/process/task-attributes-text';
import { EmptyState } from '@/shared/ui/states';

import { PriorityFilter } from './priority-filter';
import { TaskTable, type TaskTableProps } from './task-table';
import type { MyTasks } from './use-my-tasks';

function countText(reading: MyTasks): string {
  const total = reading.tasks.length;
  const single = total === 1;
  const noun = single ? 'tarefa aberta' : 'tarefas abertas';
  if (!reading.hasMore) {
    return `${total} ${noun}`;
  }
  return `${total} ${noun} ${single ? 'lida' : 'lidas'} até aqui`;
}

interface PriorityMatch {
  readonly tasks: readonly TaskData[];
  /** A prioridade escolhida no filtro; `null` com todas. */
  readonly priority: number | null;
}

function tasksWithPriority({
  tasks,
  priority,
}: PriorityMatch): readonly TaskData[] {
  if (priority === null) {
    return tasks;
  }
  return tasks.filter((task) => task.priority === priority);
}

/** Quantas das tarefas lidas têm a prioridade do filtro; vazio com todas as prioridades. */
function matchText({ tasks, priority }: PriorityMatch): string {
  return priority === null
    ? ''
    : `, ${tasks.length} com a prioridade ${priorityText(priority)}`;
}

export interface TaskListProps {
  readonly reading: MyTasks;
  /** A tabela, menos as tarefas, que vêm da leitura. */
  readonly table: Omit<TaskTableProps, 'tasks'>;
}

/**
 * As tarefas lidas, quantas são, o filtro pela prioridade e o pedido da página seguinte, com a falha dela sem tirar o
 * que já está na tela.
 *
 * NOTE: o filtro vale para as tarefas já lidas e não muda a ordem delas; o `task` não filtra a caixa pela prioridade.
 */
export function TaskList({ reading, table }: Readonly<TaskListProps>) {
  const [priority, setPriority] = useState<number | null>(null);
  const tasks = tasksWithPriority({ tasks: reading.tasks, priority });
  return (
    <>
      <PriorityFilter priority={priority} onChange={setPriority} />
      <p className="small text-body-secondary mb-2" aria-live="polite">
        {`${countText(reading)}${matchText({ tasks, priority })}`}
      </p>
      {tasks.length === 0 ? (
        <EmptyState message="Nenhuma das tarefas lidas tem esta prioridade." />
      ) : (
        <TaskTable {...table} tasks={tasks} />
      )}
      {reading.moreFailure ? (
        <p role="alert" className="small text-danger mt-2 mb-0">
          Não foi possível ler mais tarefas. {reading.moreFailure}
        </p>
      ) : null}
      {reading.hasMore ? (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          className="mt-2"
          disabled={reading.loadingMore}
          onClick={reading.loadMore}
        >
          {reading.loadingMore ? (
            <CSpinner aria-hidden="true" className="me-2" size="sm" />
          ) : null}
          Carregar mais tarefas
        </CButton>
      ) : null}
    </>
  );
}
