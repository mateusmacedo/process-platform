'use client';

import Link from 'next/link';
import { useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { DecisionReceipt, TaskData } from '@/shared/api/task-contract';
import { TaskDecisionDialog } from '@/shared/process/task-decision-dialog';
import { useOpenTasks } from '@/shared/process/use-open-tasks';
import { decidedText } from '@/shared/process/use-task-to-decide';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useCardSubjects } from '../use-card-subjects';
import { TaskFilters } from './task-filters';
import { TaskList, type TaskListProps } from './task-list';
import { useTaskFilter } from './use-task-filter';

const BOARDS_HREF = '/quadro';
const DECIDE_PERMISSION = 'tasks:complete';

interface WorkspaceTasksProps {
  readonly workspaceId: string;
  readonly canDecide: boolean;
}

function WorkspaceTasks({
  workspaceId,
  canDecide,
}: Readonly<WorkspaceTasksProps>) {
  const { filter, change } = useTaskFilter();
  const reading = useOpenTasks({
    workspaceId,
    boardId: filter.boardId || undefined,
  });
  const subjects = useCardSubjects({ workspaceId, items: reading.tasks });
  const [deciding, setDeciding] = useState<TaskData | null>(null);
  const [notice, setNotice] = useState('');

  function startDecision(task: TaskData) {
    setNotice('');
    setDeciding(task);
  }

  function finishDecision(receipt: DecisionReceipt) {
    if (deciding !== null) {
      setNotice(`${deciding.stepName}: ${decidedText(receipt)}`);
    }
    setDeciding(null);
    reading.reload();
  }

  return (
    <div className="overflow-auto">
      <TaskFilters filter={filter} boards={subjects.boards} onChange={change} />
      <output className="d-block small text-success mb-2">{notice}</output>
      <TasksContent
        reading={reading}
        subjects={subjects}
        onDecide={canDecide ? startDecision : undefined}
      />
      <TaskDecisionDialog
        task={deciding}
        workspaceId={workspaceId}
        onClose={() => setDeciding(null)}
        onDecided={finishDecision}
      />
    </div>
  );
}

function TasksContent({
  reading,
  subjects,
  onDecide,
}: Readonly<TaskListProps>) {
  if (reading.phase.kind === 'loading') {
    return <LoadingState label="Carregando as tarefas…" rows={3} />;
  }
  if (reading.phase.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar as tarefas."
        detail={reading.phase.message}
        onRetry={reading.retry}
      />
    );
  }
  if (reading.tasks.length === 0) {
    return (
      <EmptyState message="Nenhuma tarefa esperando decisão.">
        <p className="small mb-2">
          As tarefas aparecem aqui quando um cartão segue um processo e chega a
          uma etapa que pede uma pessoa.
        </p>
        <Link className="btn btn-outline-primary" href={BOARDS_HREF}>
          Ir para o quadro
        </Link>
      </EmptyState>
    );
  }
  return <TaskList reading={reading} subjects={subjects} onDecide={onDecide} />;
}

/**
 * Tela de tarefas: as tarefas abertas do workspace ativo, lidas do serviço `task`, com o filtro por quadro e, para quem
 * tem `tasks:complete`, a decisão de cada uma. Enquanto lê, mostra o carregamento; quando a leitura falha, oferece a
 * nova tentativa; e sem nenhuma tarefa, diz de onde elas vêm.
 *
 * WHY: a página ocupa a altura da janela; a lista comprida rola dentro do contêiner e não empurra o rodapé.
 */
export function TaskInbox() {
  const session = useOptionalSession();
  const workspaceId = session?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as tarefas." />
    );
  }
  return (
    <WorkspaceTasks
      key={workspaceId}
      workspaceId={workspaceId}
      canDecide={sessionAllows({ session, permission: DECIDE_PERMISSION })}
    />
  );
}
