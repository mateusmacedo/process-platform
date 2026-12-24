import { CButton } from '@coreui/react';
import Link from 'next/link';

import type { TaskData } from '@/shared/api/task-contract';
import { collectionItemText } from '@/shared/process/collection-item';
import {
  activityStateText,
  priorityText,
} from '@/shared/process/task-attributes-text';
import { candidatesText } from '@/shared/process/task-candidates-text';
import {
  dueText,
  isOverdue,
  momentText,
  ownerText,
  type TaskViewer,
  taskActionsOf,
} from '@/shared/process/task-handling';
import { TaskHistory } from '@/shared/process/task-history';
import { taskKindText } from '@/shared/process/task-kind-text';
import type { WorkspaceDirectory } from '@/shared/process/workspace-directory';

import type { CardSubjects } from '../use-card-subjects';

interface MomentProps {
  /** Data e hora, ISO 8601. */
  readonly at: string;
}

function Moment({ at }: Readonly<MomentProps>) {
  const text = momentText(at);
  if (text === '') {
    return <>—</>;
  }
  return <time dateTime={at}>{text}</time>;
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

/** O que a pessoa faz com cada tarefa da tabela. */
export interface TaskRowHandlers {
  readonly onClaim: (task: TaskData) => void;
  readonly onRelease: (task: TaskData) => void;
  readonly onDecide: (task: TaskData) => void;
  readonly onReassign: (task: TaskData) => void;
  readonly onPrioritize: (task: TaskData) => void;
}

export interface TaskTableProps extends TaskRowHandlers {
  readonly tasks: readonly TaskData[];
  readonly subjects: CardSubjects;
  readonly viewer: TaskViewer;
  /** As pessoas, os papéis e os agrupamentos do espaço, para os nomes; `null` enquanto não foram lidos. */
  readonly directory: WorkspaceDirectory | null;
  /** A hora de referência do prazo. */
  readonly now: Date;
  /** A tarefa com um pedido a caminho; os botões dela esperam. */
  readonly busyTaskId: string | null;
}

interface DueCellProps {
  readonly task: TaskData;
  readonly now: Date;
}

function DueCell({ task, now }: Readonly<DueCellProps>) {
  const overdue = isOverdue({ task, now });
  return (
    <td className="text-nowrap">
      {dueText({ task, now })}
      {overdue ? (
        <span className="badge text-bg-danger ms-2">Vencida</span>
      ) : null}
    </td>
  );
}

interface AttributeCellsProps {
  readonly task: TaskData;
}

/** A prioridade e o estado da tarefa no ciclo de vida da atividade. */
function AttributeCells({ task }: Readonly<AttributeCellsProps>) {
  return (
    <>
      <td>
        <span className="badge text-bg-secondary">
          {priorityText(task.priority)}
        </span>
      </td>
      <td>{activityStateText(task.activityState)}</td>
    </>
  );
}

interface TaskButtonsProps extends TaskRowHandlers {
  readonly task: TaskData;
  readonly viewer: TaskViewer;
  readonly now: Date;
  readonly busy: boolean;
}

interface TaskButtonProps {
  readonly label: string;
  readonly step: string;
  readonly busy: boolean;
  readonly primary?: boolean;
  readonly onClick: () => void;
}

function TaskButton({
  label,
  step,
  busy,
  primary = false,
  onClick,
}: Readonly<TaskButtonProps>) {
  return (
    <CButton
      type="button"
      color={primary ? 'primary' : 'secondary'}
      variant="outline"
      size="sm"
      disabled={busy}
      aria-label={`${label}: ${step}`}
      onClick={onClick}
    >
      {label}
    </CButton>
  );
}

/** Os botões das ações que o `task` aceita para a tarefa; sem nenhuma, um traço. */
function TaskButtons(props: Readonly<TaskButtonsProps>) {
  const { task, viewer, now, busy } = props;
  const actions = taskActionsOf({ task, viewer, now });
  const step = task.stepName;
  const any =
    actions.claim ||
    actions.release ||
    actions.decide ||
    actions.reassign ||
    actions.prioritize;
  if (!any) {
    return <span className="text-body-secondary">—</span>;
  }
  return (
    <div className="d-flex flex-wrap gap-1">
      {actions.claim ? (
        <TaskButton
          label="Assumir"
          step={step}
          busy={busy}
          onClick={() => props.onClaim(task)}
        />
      ) : null}
      {actions.decide ? (
        <TaskButton
          label="Decidir"
          step={step}
          busy={busy}
          primary
          onClick={() => props.onDecide(task)}
        />
      ) : null}
      {actions.release ? (
        <TaskButton
          label="Devolver"
          step={step}
          busy={busy}
          onClick={() => props.onRelease(task)}
        />
      ) : null}
      {actions.reassign ? (
        <TaskButton
          label="Reatribuir"
          step={step}
          busy={busy}
          onClick={() => props.onReassign(task)}
        />
      ) : null}
      {actions.prioritize ? (
        <TaskButton
          label="Alterar prioridade"
          step={step}
          busy={busy}
          onClick={() => props.onPrioritize(task)}
        />
      ) : null}
    </div>
  );
}

/**
 * Tabela das tarefas da caixa, uma por linha: a etapa, o processo, o cartão e o quadro, a prioridade, o estado, os
 * candidatos, o dono efetivo, o prazo e as ações que o `task` aceita para quem olha.
 */
export function TaskTable(props: Readonly<TaskTableProps>) {
  const { tasks, subjects, viewer, directory, now, busyTaskId } = props;
  const showActions = viewer.completes || viewer.assigns;
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">Minhas tarefas</caption>
        <thead>
          <tr>
            <th scope="col">Etapa</th>
            <th scope="col">Tipo</th>
            <th scope="col">Processo</th>
            <th scope="col">Cartão</th>
            <th scope="col">Quadro</th>
            <th scope="col">Prioridade</th>
            <th scope="col">Estado</th>
            <th scope="col">Responsável</th>
            <th scope="col">Dono efetivo</th>
            <th scope="col">Prazo</th>
            <th scope="col">Esperando desde</th>
            <th scope="col">Histórico</th>
            {showActions ? <th scope="col">Ações</th> : null}
          </tr>
        </thead>
        <tbody>
          {tasks.map((task) => (
            <tr key={task.taskId}>
              <th className="fw-normal" scope="row">
                {task.stepName}
                {task.item === undefined ? null : (
                  <span className="d-block small text-body-secondary">
                    {collectionItemText(task.item)}
                  </span>
                )}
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
              <AttributeCells task={task} />
              <td>
                {candidatesText({
                  candidates: task.candidates,
                  directory,
                  viewer,
                })}
              </td>
              <td>
                {ownerText({ owner: task.actualOwner, directory, viewer })}
              </td>
              <DueCell task={task} now={now} />
              <td className="text-nowrap">
                <Moment at={task.openedAt} />
              </td>
              <td>
                <TaskHistory
                  taskId={task.taskId}
                  viewer={viewer}
                  directory={directory}
                />
              </td>
              {showActions ? (
                <td>
                  <TaskButtons
                    {...props}
                    task={task}
                    busy={busyTaskId === task.taskId}
                  />
                </td>
              ) : null}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
