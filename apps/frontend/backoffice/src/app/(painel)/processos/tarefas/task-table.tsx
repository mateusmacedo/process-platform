import { CButton } from '@coreui/react';
import Link from 'next/link';

import type { TaskData } from '@/shared/api/task-contract';
import { taskKindText } from '@/shared/process/task-kind-text';

import type { CardSubjects } from '../use-card-subjects';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

interface MomentProps {
  /** Data e hora, ISO 8601. */
  readonly at: string;
}

function Moment({ at }: Readonly<MomentProps>) {
  const date = new Date(at);
  if (Number.isNaN(date.getTime())) {
    return <>—</>;
  }
  return <time dateTime={at}>{moment.format(date)}</time>;
}

interface TaskCardProps {
  readonly task: TaskData;
  readonly subjects: CardSubjects;
}

/** O cartão da tarefa: o link que o abre no quadro, ou por que ele não aparece. */
function TaskCard({ task, subjects }: Readonly<TaskCardProps>) {
  const card = subjects.card(task.cardId);
  if (card === undefined) {
    return <span className="text-body-secondary">Carregando…</span>;
  }
  if (card === null) {
    return <span className="text-body-secondary">Cartão indisponível</span>;
  }
  return <Link href={card.href}>{card.label}</Link>;
}

export interface TaskTableProps {
  readonly tasks: readonly TaskData[];
  readonly subjects: CardSubjects;
  /** Sem ele, a pessoa não decide tarefas neste espaço, e a coluna de ações some. */
  readonly onDecide?: (task: TaskData) => void;
}

/** Tabela das tarefas abertas, uma por linha, com o cartão, o quadro e, para quem pode, o botão de decidir. */
export function TaskTable({
  tasks,
  subjects,
  onDecide,
}: Readonly<TaskTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">Tarefas esperando decisão</caption>
        <thead>
          <tr>
            <th scope="col">Etapa</th>
            <th scope="col">Tipo</th>
            <th scope="col">Processo</th>
            <th scope="col">Cartão</th>
            <th scope="col">Quadro</th>
            <th scope="col">Esperando desde</th>
            {onDecide ? <th scope="col">Ações</th> : null}
          </tr>
        </thead>
        <tbody>
          {tasks.map((task) => (
            <tr key={task.taskId}>
              <th className="fw-normal" scope="row">
                {task.stepName}
              </th>
              <td>{taskKindText(task.nodeKind)}</td>
              <td>
                {subjects.processName(task.processId) ?? 'Processo'}{' '}
                <span className="badge text-bg-secondary">
                  Versão {task.processVersion}
                </span>
              </td>
              <td>
                <TaskCard task={task} subjects={subjects} />
              </td>
              <td>{subjects.boardName(task.boardId) ?? '—'}</td>
              <td className="text-nowrap">
                <Moment at={task.openedAt} />
              </td>
              {onDecide ? (
                <td>
                  <CButton
                    type="button"
                    color="primary"
                    variant="outline"
                    size="sm"
                    aria-label={`Decidir: ${task.stepName}`}
                    onClick={() => onDecide(task)}
                  >
                    Decidir
                  </CButton>
                </td>
              ) : null}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
