import { CButton } from '@coreui/react';

import type { TaskData } from '@/shared/api/task-contract';
import { type TaskViewer, taskActionsOf } from '@/shared/process/task-handling';
import { taskKindText } from '@/shared/process/task-kind-text';
import type { WorkspaceDirectory } from '@/shared/process/workspace-directory';

import type { BoardCard, BoardLane } from './model/board';
import { cardKey } from './model/card-key';
import { TaskFacts } from './task-facts';

const COLUMNS: readonly string[] = [
  'Cartão',
  'Coluna',
  'Etapa',
  'Tipo',
  'Responsável',
  'Desde',
];

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

function formatMoment(at: string): string {
  const date = new Date(at);
  return Number.isNaN(date.getTime()) ? '' : moment.format(date);
}

/** Uma etapa pendente do quadro: a tarefa do serviço e, quando o quadro já leu o cartão dela, o cartão e a coluna. */
export interface PendingStep {
  readonly task: TaskData;
  readonly card?: BoardCard;
  readonly lane?: BoardLane;
  /** O nome do responsável pelo cartão, quando ele tem. */
  readonly assignee?: string;
}

/** Quem olha as etapas, a lista do espaço para os nomes e a hora de referência do prazo. */
export interface StepsViewer {
  readonly viewer: TaskViewer;
  readonly directory: WorkspaceDirectory | null;
  readonly now: Date;
}

export interface PendingStepsTableProps {
  readonly steps: readonly PendingStep[];
  readonly keyPrefix: string;
  readonly onOpen: (cardId: string) => void;
  /** Sem ele, a pessoa não decide tarefas neste espaço. */
  readonly onDecide?: (task: TaskData) => void;
  /** Sem ele, a pessoa não reatribui tarefas neste espaço (`tasks:assign`); sem os dois, a coluna de ações some. */
  readonly onReassign?: (task: TaskData) => void;
  readonly looking: StepsViewer;
}

/**
 * Tabela das etapas pendentes: uma por linha, com o cartão dono, a coluna dele, a etapa (com quem responde por ela,
 * com quem está e o prazo), o tipo, o responsável pelo cartão, desde quando ela espera e, quando o `task` aceitaria, o
 * botão de decidir. O título do cartão abre o cartão.
 */
export function PendingStepsTable({
  steps,
  keyPrefix,
  onOpen,
  onDecide,
  onReassign,
  looking,
}: Readonly<PendingStepsTableProps>) {
  const showActions = onDecide !== undefined || onReassign !== undefined;
  return (
    <div className="table-responsive kanban-steps">
      <table className="table table-sm table-hover align-middle mb-0">
        <caption className="visually-hidden">
          Etapas pendentes do quadro, uma por linha
        </caption>
        <thead>
          <tr>
            {COLUMNS.map((column) => (
              <th key={column} scope="col">
                {column}
              </th>
            ))}
            {showActions ? <th scope="col">Ações</th> : null}
          </tr>
        </thead>
        <tbody>
          {steps.map((step) => (
            <StepRow
              key={step.task.taskId}
              step={step}
              keyPrefix={keyPrefix}
              onOpen={onOpen}
              onDecide={onDecide}
              onReassign={onReassign}
              showActions={showActions}
              looking={looking}
            />
          ))}
        </tbody>
      </table>
    </div>
  );
}

interface StepRowProps {
  readonly step: PendingStep;
  readonly keyPrefix: string;
  readonly onOpen: (cardId: string) => void;
  readonly onDecide?: (task: TaskData) => void;
  readonly onReassign?: (task: TaskData) => void;
  readonly showActions: boolean;
  readonly looking: StepsViewer;
}

interface StepCardProps {
  readonly card?: BoardCard;
  readonly keyPrefix: string;
  readonly onOpen: (cardId: string) => void;
}

function StepCard({ card, keyPrefix, onOpen }: Readonly<StepCardProps>) {
  if (card === undefined) {
    return <span className="text-body-secondary">Cartão fora da tela</span>;
  }
  return (
    <>
      <span className="text-nowrap text-body-secondary me-2">
        {cardKey({ card, prefix: keyPrefix })}
      </span>
      <button
        type="button"
        className="btn btn-link p-0 text-start align-baseline"
        data-card-open={card.id}
        onClick={() => onOpen(card.id)}
      >
        {card.title}
      </button>
    </>
  );
}

function StepRow({
  step,
  keyPrefix,
  onOpen,
  onDecide,
  onReassign,
  showActions,
  looking,
}: Readonly<StepRowProps>) {
  const { task, card, lane } = step;
  const { viewer, directory, now } = looking;
  const actions = taskActionsOf({ task, viewer, now });
  const offersDecision =
    onDecide !== undefined && (actions.decide || actions.decideAfterResume);
  const offersReassign = onReassign !== undefined && actions.reassign;
  return (
    <tr>
      <td>
        <StepCard card={card} keyPrefix={keyPrefix} onOpen={onOpen} />
      </td>
      <td>{lane?.title ?? '—'}</td>
      <th scope="row" className="fw-normal">
        {task.subject}
        {task.subject === task.stepName ? null : (
          <span className="d-block small text-body-secondary">
            {task.stepName}
          </span>
        )}
        <TaskFacts
          task={task}
          viewer={viewer}
          directory={directory}
          now={now}
        />
      </th>
      <td>{taskKindText(task.nodeKind)}</td>
      <td>{step.assignee ?? '—'}</td>
      <td className="text-nowrap">
        <time dateTime={task.openedAt}>{formatMoment(task.openedAt)}</time>
      </td>
      {showActions ? (
        <td>
          <div className="d-flex flex-wrap gap-1">
            {offersDecision ? (
              <CButton
                type="button"
                color="primary"
                variant="outline"
                size="sm"
                disabled={!actions.decide}
                aria-label={`Decidir: ${task.subject}`}
                onClick={() => onDecide?.(task)}
              >
                Decidir
              </CButton>
            ) : null}
            {offersReassign ? (
              <CButton
                type="button"
                color="secondary"
                variant="outline"
                size="sm"
                aria-label={`Reatribuir: ${task.subject}`}
                onClick={() => onReassign?.(task)}
              >
                Reatribuir
              </CButton>
            ) : null}
            {offersDecision || offersReassign ? null : (
              <span className="text-body-secondary">—</span>
            )}
          </div>
        </td>
      ) : null}
    </tr>
  );
}
