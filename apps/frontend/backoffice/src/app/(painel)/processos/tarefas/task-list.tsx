import { CButton, CSpinner } from '@coreui/react';

import type { TaskData } from '@/shared/api/task-contract';
import type { OpenTasks } from '@/shared/process/use-open-tasks';
import type { CardSubjects } from '../use-card-subjects';
import { TaskTable } from './task-table';

function countText(reading: OpenTasks): string {
  const total = reading.tasks.length;
  const single = total === 1;
  const noun = single ? 'tarefa aberta' : 'tarefas abertas';
  if (!reading.hasMore) {
    return `${total} ${noun}`;
  }
  return `${total} ${noun} ${single ? 'lida' : 'lidas'} até aqui`;
}

export interface TaskListProps {
  readonly reading: OpenTasks;
  readonly subjects: CardSubjects;
  readonly onDecide?: (task: TaskData) => void;
}

/** As tarefas lidas, quantas são e o pedido da página seguinte, com a falha dela sem tirar o que já está na tela. */
export function TaskList({
  reading,
  subjects,
  onDecide,
}: Readonly<TaskListProps>) {
  return (
    <>
      <p className="small text-body-secondary mb-2" aria-live="polite">
        {countText(reading)}
      </p>
      <TaskTable
        tasks={reading.tasks}
        subjects={subjects}
        onDecide={onDecide}
      />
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
