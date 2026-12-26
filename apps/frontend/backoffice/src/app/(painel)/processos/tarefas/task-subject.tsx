import type { TaskData } from '@/shared/api/task-contract';
import { collectionItemText } from '@/shared/process/collection-item';
import { stepInstanceText } from '@/shared/process/step-instance-text';

export interface TaskSubjectProps {
  readonly task: TaskData;
}

/**
 * Do que a tarefa trata e, embaixo, a etapa, quando o assunto diz outra coisa, e o item do "para cada" ou a instância da
 * etapa que se repete.
 */
export function TaskSubject({ task }: Readonly<TaskSubjectProps>) {
  return (
    <>
      {task.subject}
      {task.subject === task.stepName ? null : (
        <span className="d-block small text-body-secondary">
          {task.stepName}
        </span>
      )}
      {task.item === undefined ? null : (
        <span className="d-block small text-body-secondary">
          {collectionItemText(task.item)}
        </span>
      )}
      {task.repetition === undefined ? null : (
        <span className="d-block small text-body-secondary">
          {stepInstanceText(task.repetition)}
        </span>
      )}
    </>
  );
}
