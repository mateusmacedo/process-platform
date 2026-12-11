import { CButton } from '@coreui/react';

import type { TaskData } from '@/shared/api/task-contract';
import { taskKindText } from '@/shared/process/task-kind-text';

import type { BoardCard, BoardLane } from './model/board';
import { cardKey } from './model/card-key';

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

export interface PendingStepsTableProps {
  readonly steps: readonly PendingStep[];
  readonly keyPrefix: string;
  readonly onOpen: (cardId: string) => void;
  /** Sem ele, a pessoa não decide tarefas neste espaço, e a coluna de ações some. */
  readonly onDecide?: (task: TaskData) => void;
}

/**
 * Tabela das etapas pendentes: uma por linha, com o cartão dono, a coluna dele, o tipo da etapa, o responsável, desde
 * quando ela espera e, para quem pode, o botão de decidir. O título do cartão abre o cartão.
 */
export function PendingStepsTable({
  steps,
  keyPrefix,
  onOpen,
  onDecide,
}: Readonly<PendingStepsTableProps>) {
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
            {onDecide ? <th scope="col">Ações</th> : null}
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
}: Readonly<StepRowProps>) {
  const { task, card, lane } = step;
  return (
    <tr>
      <td>
        <StepCard card={card} keyPrefix={keyPrefix} onOpen={onOpen} />
      </td>
      <td>{lane?.title ?? '—'}</td>
      <th scope="row" className="fw-normal">
        {task.stepName}
      </th>
      <td>{taskKindText(task.nodeKind)}</td>
      <td>{step.assignee ?? '—'}</td>
      <td className="text-nowrap">
        <time dateTime={task.openedAt}>{formatMoment(task.openedAt)}</time>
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
  );
}
