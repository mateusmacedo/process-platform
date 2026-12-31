import { CButton, CSpinner } from '@coreui/react';
import { useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { DecisionReceipt, TaskData } from '@/shared/api/task-contract';
import { ReassignDialog } from '@/shared/process/reassign-dialog';
import { TaskDecisionDialog } from '@/shared/process/task-decision-dialog';
import { type OpenTasks, useOpenTasks } from '@/shared/process/use-open-tasks';
import { useReassignment } from '@/shared/process/use-reassignment';
import { decidedText } from '@/shared/process/use-task-to-decide';
import { useTaskViewer } from '@/shared/process/use-task-viewer';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { type Board, type BoardPerson, findCard } from './model/board';
import {
  type PendingStep,
  PendingStepsTable,
  type StepsViewer,
} from './pending-steps-table';
import type { BoardFilter } from './use-board-filter';

const READ_PERMISSION = 'tasks:read';
const DECIDE_PERMISSION = 'tasks:complete';
const ASSIGN_PERMISSION = 'tasks:assign';

function plural(count: number): string {
  return count === 1 ? 'etapa pendente' : 'etapas pendentes';
}

interface SummaryParams {
  readonly shown: number;
  readonly total: number;
}

/** Quantas etapas a tabela mostra, de quantas o quadro tem até aqui. */
function summaryText({ shown, total }: SummaryParams): string {
  if (shown === total) {
    return `${total} ${plural(total)}`;
  }
  return `${shown} de ${total} ${plural(total)}`;
}

interface StepsOfParams {
  readonly tasks: readonly TaskData[];
  readonly board: Board;
  readonly people: readonly BoardPerson[];
}

/** Cada tarefa com o cartão e a coluna que o quadro já leu, e o nome do responsável pelo cartão. */
function stepsOf({ tasks, board, people }: StepsOfParams): PendingStep[] {
  const steps: PendingStep[] = [];
  for (const task of tasks) {
    const location = findCard({ lanes: board.lanes, cardId: task.cardId });
    const assigneeId = location?.card.assigneeId;
    steps.push({
      task,
      card: location?.card,
      lane: location?.lane,
      assignee: people.find((person) => person.id === assigneeId)?.name,
    });
  }
  return steps;
}

export interface PendingStepsViewProps {
  readonly board: Board;
  /** O quadro no serviço, cujas tarefas a visão lê; sem ele, não há o que ler. */
  readonly boardId?: string;
  /** Os membros do espaço, que dão o nome do responsável de cada cartão. */
  readonly people: readonly BoardPerson[];
  /** A busca e os filtros da barra do quadro, que valem pelo cartão dono da etapa. */
  readonly filter: Pick<BoardFilter, 'filtering' | 'matches'>;
  readonly onOpen: (cardId: string) => void;
}

interface BoardStepsProps extends Omit<PendingStepsViewProps, 'boardId'> {
  readonly workspaceId: string;
  readonly boardId: string;
  readonly canDecide: boolean;
  readonly canReassign: boolean;
}

interface StepsBodyProps extends BoardStepsProps {
  readonly reading: OpenTasks;
  readonly onDecide?: (task: TaskData) => void;
  readonly onReassign?: (task: TaskData) => void;
  readonly looking: StepsViewer;
}

function StepsBody(props: Readonly<StepsBodyProps>) {
  const { reading, board, people, filter, onOpen, onDecide, onReassign } =
    props;
  const { looking } = props;
  if (reading.phase.kind === 'loading') {
    return <LoadingState label="Carregando as etapas…" rows={3} />;
  }
  if (reading.phase.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar as etapas do quadro."
        detail={reading.phase.message}
        onRetry={reading.retry}
      />
    );
  }
  if (reading.tasks.length === 0) {
    return (
      <EmptyState message="Nenhuma etapa pendente no quadro.">
        <p className="small mb-0">
          As etapas dos processos em andamento nos cartões aparecem aqui.
        </p>
      </EmptyState>
    );
  }
  const all = stepsOf({ tasks: reading.tasks, board, people });
  const shown = all.filter(
    (step) =>
      !filter.filtering ||
      (step.card !== undefined && filter.matches(step.card)),
  );
  return (
    <div>
      <p className="small text-body-secondary mb-2" aria-live="polite">
        {summaryText({ shown: shown.length, total: all.length })}
      </p>
      {shown.length > 0 ? (
        <PendingStepsTable
          steps={shown}
          keyPrefix={board.config.keyPrefix}
          onOpen={onOpen}
          onDecide={onDecide}
          onReassign={onReassign}
          looking={looking}
        />
      ) : (
        <EmptyState message="Nenhuma etapa pendente com os filtros escolhidos." />
      )}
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
          Carregar mais etapas
        </CButton>
      ) : null}
    </div>
  );
}

function BoardSteps(props: Readonly<BoardStepsProps>) {
  const { workspaceId, boardId, canDecide, canReassign } = props;
  const reading = useOpenTasks({ workspaceId, boardId });
  const { viewer, directory } = useTaskViewer();
  const [deciding, setDeciding] = useState<TaskData | null>(null);
  const [notice, setNotice] = useState('');
  const reassignment = useReassignment({
    workspaceId,
    onDone: (message) => {
      setNotice(message);
      reading.reload();
    },
    onStale: reading.reload,
  });

  function finishDecision(receipt: DecisionReceipt) {
    if (deciding !== null) {
      setNotice(`${deciding.subject}: ${decidedText(receipt)}`);
    }
    setDeciding(null);
    reading.reload();
  }

  return (
    <>
      <output className="d-block small text-success mb-2">{notice}</output>
      <StepsBody
        {...props}
        reading={reading}
        onDecide={canDecide ? setDeciding : undefined}
        onReassign={canReassign ? reassignment.open : undefined}
        looking={{ viewer, directory, now: new Date() }}
      />
      <ReassignDialog
        task={reassignment.task}
        busy={reassignment.busy}
        problem={reassignment.problem}
        refused={reassignment.refused}
        onConfirm={reassignment.confirm}
        onCancel={reassignment.close}
      />
      <TaskDecisionDialog
        task={deciding}
        workspaceId={workspaceId}
        onClose={() => setDeciding(null)}
        onDecided={finishDecision}
      />
    </>
  );
}

/**
 * Visão "Etapas": as tarefas abertas do quadro que a pessoa vê, lidas do serviço `task`, da que espera há mais tempo
 * para a mais nova, com o cartão e a coluna de cada uma, quem responde por ela, com quem está e o prazo e, para quem
 * tem `tasks:complete` e responde pela etapa, a decisão e, para quem tem `tasks:assign`, a reatribuição. A busca e os
 * filtros da barra do quadro valem aqui pelo cartão dono da etapa.
 */
export function PendingStepsView(props: Readonly<PendingStepsViewProps>) {
  const session = useOptionalSession();
  const workspaceId = session?.activeWorkspace?.id;
  const { boardId } = props;
  if (!workspaceId || !boardId) {
    return (
      <EmptyState message="As etapas aparecem no quadro de um espaço de trabalho." />
    );
  }
  if (!sessionAllows({ session, permission: READ_PERMISSION })) {
    return (
      <EmptyState message="Ver as etapas pede a permissão de ver tarefas neste espaço." />
    );
  }
  return (
    <BoardSteps
      {...props}
      workspaceId={workspaceId}
      boardId={boardId}
      canDecide={sessionAllows({ session, permission: DECIDE_PERMISSION })}
      canReassign={sessionAllows({ session, permission: ASSIGN_PERMISSION })}
    />
  );
}
