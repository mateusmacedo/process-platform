'use client';

import { useMemo } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import { useRealtime } from '@/shared/hooks/use-realtime';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { ReassignDialog } from '@/shared/process/reassign-dialog';
import { TaskDecisionDialog } from '@/shared/process/task-decision-dialog';
import { useTaskViewer } from '@/shared/process/use-task-viewer';
import {
  type DirectorySource,
  defaultWorkspaceReader,
  type WorkspaceDetailsReader,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import { PanelLink } from '@/shared/ui/panel-link';
import { RealtimeNote } from '@/shared/ui/realtime-note';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { useCardSubjects } from '../use-card-subjects';
import { PrioritizeDialog } from './prioritize-dialog';
import { TaskList, type TaskListProps } from './task-list';
import { useInboxActions } from './use-inbox-actions';
import { type MyTasks, useMyTasks } from './use-my-tasks';

const BOARDS_HREF = '/quadro';
const MY_TASKS_RESOURCE = 'tasks:mine';

interface MyTasksScreenProps {
  readonly workspaceId: string;
}

/** A caixa do workspace: a lista, os avisos de cada ação e as janelas de decidir, de reatribuir e da prioridade. */
function MyTasksScreen({ workspaceId }: Readonly<MyTasksScreenProps>) {
  const reading = useMyTasks(workspaceId);
  const realtime = useRealtime({
    workspaceId,
    resources: [MY_TASKS_RESOURCE],
    enabled: reading.phase.kind === 'ready',
    onChange: reading.reload,
    onResync: reading.reload,
  });
  const subjects = useCardSubjects({ workspaceId, items: reading.tasks });
  const { viewer, directory } = useTaskViewer();
  const actions = useInboxActions({ workspaceId, reload: reading.reload });
  const table: TaskListProps['table'] = {
    ...actions,
    subjects,
    viewer,
    directory,
    now: new Date(),
  };
  return (
    <div className="overflow-auto">
      <output className="d-block small text-success mb-2">
        {actions.feedback.notice}
      </output>
      {actions.feedback.problem ? (
        <p role="alert" className="small text-danger mb-2">
          {actions.feedback.problem}
        </p>
      ) : null}
      <RealtimeNote status={realtime} />
      <TasksContent reading={reading} table={table} />
      <TaskDecisionDialog
        task={actions.deciding}
        workspaceId={workspaceId}
        onClose={actions.closeDecision}
        onDecided={actions.finishDecision}
      />
      <ReassignDialog
        task={actions.reassignment.task}
        busy={actions.reassignment.busy}
        problem={actions.reassignment.problem}
        refused={actions.reassignment.refused}
        onConfirm={actions.reassignment.confirm}
        onCancel={actions.reassignment.close}
      />
      <PrioritizeDialog
        task={actions.prioritization.task}
        busy={actions.prioritization.busy}
        problem={actions.prioritization.problem}
        onConfirm={actions.prioritization.confirm}
        onCancel={actions.prioritization.close}
      />
    </div>
  );
}

interface TasksContentProps {
  readonly reading: MyTasks;
  readonly table: TaskListProps['table'];
}

function TasksContent({ reading, table }: Readonly<TasksContentProps>) {
  useScreenReady(reading.phase.kind !== 'ready');
  if (reading.phase.kind === 'loading') {
    return <LoadingState label="Carregando as tarefas…" rows={3} />;
  }
  if (reading.phase.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar as suas tarefas."
        detail={reading.phase.message}
        onRetry={reading.retry}
      />
    );
  }
  if (reading.tasks.length === 0) {
    return (
      <EmptyState message="Nenhuma tarefa para você neste espaço.">
        <p className="small mb-2">
          Aparecem aqui as tarefas suas, as dos papéis, grupos, cargos e
          unidades de que você faz parte neste espaço e as de qualquer membro,
          quando um cartão chega a uma etapa que pede uma pessoa.
        </p>
        <PanelLink className="btn btn-outline-primary" href={BOARDS_HREF}>
          Ir para o quadro
        </PanelLink>
      </EmptyState>
    );
  }
  return <TaskList reading={reading} table={table} />;
}

export interface TaskInboxProps {
  /** Os membros, os papéis e os agrupamentos do espaço, para os nomes e a reatribuição; por padrão, os do `access`. */
  readonly people?: WorkspaceDetailsReader;
}

/**
 * "Minhas tarefas": as tarefas abertas pelas quais a pessoa logada responde no workspace ativo (as dela, as dos papéis,
 * grupos, cargos e unidades dela e as de qualquer membro), lidas do serviço `task`, com a prioridade, o estado, os
 * candidatos, o dono efetivo e o prazo de cada uma, e as ações que o `task` aceita: assumir, devolver e decidir, com
 * `tasks:complete`, e reatribuir e alterar a prioridade, com `tasks:assign`.
 *
 * WHY: a página ocupa a altura da janela; a lista comprida rola dentro do contêiner e não empurra o rodapé.
 */
export function TaskInbox({
  people = defaultWorkspaceReader,
}: Readonly<TaskInboxProps>) {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const source = useMemo<DirectorySource | null>(
    () => (workspaceId ? { workspaceId, reader: people } : null),
    [workspaceId, people],
  );
  if (source === null) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as tarefas." />
    );
  }
  return (
    <WorkspaceDirectoryProvider key={source.workspaceId} source={source}>
      <MyTasksScreen workspaceId={source.workspaceId} />
    </WorkspaceDirectoryProvider>
  );
}
