import Link from 'next/link';

import type { BoardTask } from '@/shared/process/board-tasks';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

interface MomentProps {
  /** Data e hora, ISO 8601. */
  readonly at: string;
}

function Moment({ at }: Readonly<MomentProps>) {
  return <time dateTime={at}>{moment.format(new Date(at))}</time>;
}

interface TaskStepProps {
  readonly task: BoardTask;
}

/** O nome da etapa e a situação dela. O atraso, a pausa e a entrega vêm escritos, e não só na cor. */
function TaskStep({ task }: Readonly<TaskStepProps>) {
  return (
    <>
      {task.step}
      {task.overdue && (
        <>
          {' '}
          <span className="badge text-bg-danger">Atrasada</span>
        </>
      )}
      {task.paused && (
        <>
          {' '}
          <span className="badge text-bg-warning">Pausada</span>
        </>
      )}
      {task.delegated && (
        <>
          {' '}
          <span className="badge border text-body">Com card filho</span>
        </>
      )}
    </>
  );
}

export interface TaskTableProps {
  /** Tarefas já filtradas, na ordem em que aparecem. */
  readonly tasks: readonly BoardTask[];
}

/** Tabela das tarefas, uma por linha, com o link do card no quadro, que é onde a tarefa é resolvida. */
export function TaskTable({ tasks }: Readonly<TaskTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">Tarefas esperando ação</caption>
        <thead>
          <tr>
            <th scope="col">Etapa</th>
            <th scope="col">Processo</th>
            <th scope="col">Card</th>
            <th scope="col">Quadro</th>
            <th scope="col">Papel</th>
            <th scope="col">Responsável</th>
            <th scope="col">Esperando desde</th>
            <th scope="col">Prazo</th>
          </tr>
        </thead>
        <tbody>
          {tasks.map((task) => (
            <tr key={task.id}>
              <th className="fw-normal" scope="row">
                <TaskStep task={task} />
              </th>
              <td>
                {task.processName}{' '}
                <span className="badge text-bg-secondary">
                  Versão {task.version}
                </span>
              </td>
              <td>
                <Link href={task.cardHref}>{task.cardLabel}</Link>
              </td>
              <td>{task.boardName}</td>
              <td>{task.role ?? 'Sem papel'}</td>
              <td>{task.assignee ?? 'Sem responsável'}</td>
              <td className="text-nowrap">
                <Moment at={task.since} />
              </td>
              <td className="text-nowrap">
                {task.dueAt ? <Moment at={task.dueAt} /> : 'Sem prazo'}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
