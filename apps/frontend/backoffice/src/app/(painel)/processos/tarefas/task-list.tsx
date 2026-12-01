import {
  type BoardTask,
  filterTasks,
  knownTaskFilter,
  taskAssignees,
  taskRoles,
} from '@/shared/process/board-tasks';

import { TaskFilters } from './task-filters';
import { TaskTable } from './task-table';
import { useTaskFilter } from './use-task-filter';

interface CountTextParams {
  readonly shown: number;
  readonly total: number;
}

function countText({ shown, total }: CountTextParams): string {
  const noun = total === 1 ? 'tarefa' : 'tarefas';
  return shown === total ? `${total} ${noun}` : `${shown} de ${total} ${noun}`;
}

export interface TaskListProps {
  /** Todas as tarefas lidas, já na ordem em que aparecem. */
  readonly tasks: readonly BoardTask[];
}

/** As tarefas com os filtros: quantas passam, a tabela delas e o aviso de quando nenhuma passa. */
export function TaskList({ tasks }: Readonly<TaskListProps>) {
  const { filter: stored, change } = useTaskFilter();
  const roles = taskRoles(tasks);
  const assignees = taskAssignees(tasks);
  const filter = knownTaskFilter({ filter: stored, roles, assignees });
  const shown = filterTasks({ tasks, filter });

  return (
    <>
      <TaskFilters
        filter={filter}
        roles={roles}
        assignees={assignees}
        onChange={change}
      />
      <p className="small text-body-secondary mb-2" aria-live="polite">
        {countText({ shown: shown.length, total: tasks.length })}
      </p>
      {shown.length === 0 ? (
        <p className="mb-0">Nenhuma tarefa passa nos filtros escolhidos.</p>
      ) : (
        <TaskTable tasks={shown} />
      )}
    </>
  );
}
