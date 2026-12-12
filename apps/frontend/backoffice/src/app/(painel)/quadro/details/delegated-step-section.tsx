'use client';

import { CButton } from '@coreui/react';
import { useCallback, useEffect, useId, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskData, TaskState } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { TaskDecisionDialog } from '@/shared/process/task-decision-dialog';
import { taskActionsOf } from '@/shared/process/task-handling';
import { taskKindText } from '@/shared/process/task-kind-text';
import { decidedText } from '@/shared/process/use-task-to-decide';
import { useTaskViewer } from '@/shared/process/use-task-viewer';
import { ErrorState, LoadingState } from '@/shared/ui/states';

import type { Announce } from '../board-notices';
import { useCardProcessScope } from '../card-process-scope';
import type { BoardCard } from '../model/board';
import { TaskFacts } from '../task-facts';

const STATE_TEXT: Readonly<Record<TaskState, string>> = {
  open: 'Aberta: espera a decisão.',
  blocked: 'Bloqueada: o processo do cartão dono está pausado.',
  decided: 'Decidida.',
  superseded: 'Superada: o processo seguiu sem ela.',
  closed: 'Fechada: o processo do cartão dono terminou.',
  expired: 'Vencida: o prazo passou antes da decisão.',
};

type TaskReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly task: TaskData };

interface UseDelegatedTaskParams {
  readonly workspaceId: string;
  readonly taskId: string;
}

interface DelegatedTaskReading {
  readonly reading: TaskReading;
  readonly reread: () => void;
}

function useDelegatedTask({
  workspaceId,
  taskId,
}: UseDelegatedTaskParams): DelegatedTaskReading {
  const { tasks: api } = usePanelApi();
  const [reading, setReading] = useState<TaskReading>({ kind: 'loading' });
  const read = useCallback(async () => {
    const result = await api.viewTask({ workspaceId, taskId });
    setReading(
      result.ok
        ? { kind: 'ready', task: result.value }
        : { kind: 'failed', message: taskErrorMessage(result.error) },
    );
  }, [api, workspaceId, taskId]);
  useEffect(() => {
    void read();
  }, [read]);
  return { reading, reread: () => void read() };
}

interface DelegatedTaskProps {
  readonly task: TaskData;
  readonly workspaceId: string;
  readonly canDecide: boolean;
  readonly onOpenCard: (cardId: string) => void;
  readonly onDecided: (text: string) => void;
}

function DelegatedTask({
  task,
  workspaceId,
  canDecide,
  onOpenCard,
  onDecided,
}: Readonly<DelegatedTaskProps>) {
  const [deciding, setDeciding] = useState(false);
  const { viewer, directory } = useTaskViewer();
  const now = new Date();
  const decides = canDecide && taskActionsOf({ task, viewer, now }).decide;
  return (
    <div className="d-grid gap-2 small">
      <p className="mb-0">
        Este cartão executa a etapa <strong>{task.stepName}</strong> (
        {taskKindText(task.nodeKind)}) do processo de outro cartão.
      </p>
      <p className="mb-0 text-body-secondary">{STATE_TEXT[task.state]}</p>
      <TaskFacts task={task} viewer={viewer} directory={directory} now={now} />
      {task.rejection ? (
        <p role="alert" className="mb-0 text-danger">
          O processo recusou a decisão anterior: {task.rejection}
        </p>
      ) : null}
      <div className="d-flex flex-wrap gap-2">
        <CButton
          size="sm"
          color="secondary"
          variant="outline"
          onClick={() => onOpenCard(task.cardId)}
        >
          Abrir o cartão dono
        </CButton>
        {decides ? (
          <CButton size="sm" color="primary" onClick={() => setDeciding(true)}>
            Decidir a etapa
          </CButton>
        ) : null}
      </div>
      <TaskDecisionDialog
        task={deciding ? task : null}
        workspaceId={workspaceId}
        onClose={() => setDeciding(false)}
        onDecided={(receipt) => {
          setDeciding(false);
          onDecided(decidedText(receipt));
        }}
      />
    </div>
  );
}

export interface DelegatedStepSectionProps {
  readonly card: BoardCard;
  readonly onOpenCard: (cardId: string) => void;
  readonly onAnnounce?: Announce;
}

interface DelegatedStepReadingProps extends DelegatedStepSectionProps {
  readonly workspaceId: string;
  readonly taskId: string;
  readonly canDecide: boolean;
}

function DelegatedStepReading({
  workspaceId,
  taskId,
  canDecide,
  onOpenCard,
  onAnnounce,
}: Readonly<DelegatedStepReadingProps>) {
  const { reading, reread } = useDelegatedTask({ workspaceId, taskId });
  if (reading.kind === 'loading') {
    return <LoadingState rows={1} label="Lendo a etapa delegada…" />;
  }
  if (reading.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível ler a etapa que este cartão executa."
        detail={reading.message}
        onRetry={reread}
      />
    );
  }
  return (
    <DelegatedTask
      task={reading.task}
      workspaceId={workspaceId}
      canDecide={canDecide}
      onOpenCard={onOpenCard}
      onDecided={(text) => {
        onAnnounce?.(text);
        reread();
      }}
    />
  );
}

/**
 * Seção "Etapa do processo" do card filho que executa a etapa de outro card: a etapa lida do serviço `task`, o
 * caminho para o card dono e a decisão pela rota do `task`, para quem tem `tasks:complete`.
 */
export function DelegatedStepSection(
  props: Readonly<DelegatedStepSectionProps>,
) {
  const headingId = useId();
  const scope = useCardProcessScope();
  const taskId = props.card.delegatedTaskId;
  if (taskId === undefined || scope === null) {
    return null;
  }
  return (
    <section aria-labelledby={headingId} className="kanban-process">
      <h3 id={headingId} className="h6">
        Etapa do processo
      </h3>
      <DelegatedStepReading
        {...props}
        workspaceId={scope.workspaceId}
        taskId={taskId}
        canDecide={scope.permissions.decide}
      />
    </section>
  );
}
