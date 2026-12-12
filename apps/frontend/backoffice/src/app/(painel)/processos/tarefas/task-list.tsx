import { CButton, CSpinner } from '@coreui/react';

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

export interface TaskListProps {
  readonly reading: MyTasks;
  /** A tabela, menos as tarefas, que vêm da leitura. */
  readonly table: Omit<TaskTableProps, 'tasks'>;
}

/** As tarefas lidas, quantas são e o pedido da página seguinte, com a falha dela sem tirar o que já está na tela. */
export function TaskList({ reading, table }: Readonly<TaskListProps>) {
  return (
    <>
      <p className="small text-body-secondary mb-2" aria-live="polite">
        {countText(reading)}
      </p>
      <TaskTable {...table} tasks={reading.tasks} />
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
