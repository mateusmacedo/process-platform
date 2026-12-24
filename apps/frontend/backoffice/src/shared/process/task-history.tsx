'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import type { ActivityEntryData } from '@/shared/api/card-extras-contract';
import { isSystemActor, taskActivityText } from './task-activity-text';
import { candidateText } from './task-candidates-text';
import { momentText, type TaskViewer } from './task-handling';
import { useTaskActivity } from './use-task-activity';
import type { WorkspaceDirectory } from './workspace-directory';

export interface TaskHistoryProps {
  readonly taskId: string;
  readonly viewer: TaskViewer;
  readonly directory: WorkspaceDirectory | null;
}

interface ActorParams {
  readonly entry: ActivityEntryData;
  readonly viewer: TaskViewer;
  readonly directory: WorkspaceDirectory | null;
}

function actorText({ entry, viewer, directory }: ActorParams): string {
  if (entry.actor === '' || isSystemActor(entry.actor)) {
    return 'Sistema';
  }
  return candidateText({
    candidate: { kind: 'person', id: entry.actor },
    directory,
    viewer,
  });
}

interface TaskHistoryListProps extends TaskHistoryProps {
  readonly workspaceId: string;
}

function TaskHistoryList({
  workspaceId,
  taskId,
  viewer,
  directory,
}: Readonly<TaskHistoryListProps>) {
  const history = useTaskActivity({ workspaceId, taskId });
  if (history.phase.kind === 'loading') {
    return (
      <output className="d-block text-body-secondary mt-1">
        Carregando o histórico…
      </output>
    );
  }
  if (history.phase.kind === 'failed') {
    return (
      <div className="mt-1" role="alert">
        <span className="text-danger me-2">{history.phase.message}</span>
        <CButton
          size="sm"
          color="secondary"
          variant="outline"
          onClick={history.retry}
        >
          Ler o histórico de novo
        </CButton>
      </div>
    );
  }
  if (history.items.length === 0) {
    return (
      <p className="text-body-secondary mt-1 mb-0">Nenhum registro ainda.</p>
    );
  }
  return (
    <>
      <ol className="list-unstyled mt-1 mb-1 d-grid gap-1">
        {history.items.map((entry) => (
          <li key={entry.eventId}>
            {taskActivityText(entry)}{' '}
            <span className="text-body-secondary">
              por {actorText({ entry, viewer, directory })},{' '}
              <time dateTime={entry.occurredAt}>
                {momentText(entry.occurredAt)}
              </time>
            </span>
          </li>
        ))}
      </ol>
      {history.moreFailure ? (
        <p role="alert" className="text-danger mb-1">
          {history.moreFailure}
        </p>
      ) : null}
      {history.hasMore ? (
        <CButton
          size="sm"
          color="link"
          className="px-0"
          disabled={history.loadingMore}
          onClick={history.loadMore}
        >
          {history.moreFailure
            ? 'Tentar de novo'
            : 'Ver registros mais antigos'}
        </CButton>
      ) : null}
    </>
  );
}

/**
 * O histórico de uma tarefa, recolhido: o painel só o lê do serviço `task` quando a pessoa abre, com os estados
 * carregando, vazio e erro, e a página seguinte quando ela pede.
 */
export function TaskHistory(props: Readonly<TaskHistoryProps>) {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const [opened, setOpened] = useState(false);
  if (!workspaceId) {
    return null;
  }
  return (
    <details
      className="small mt-1"
      onToggle={(event) => setOpened(event.currentTarget.open)}
    >
      <summary>Histórico</summary>
      {opened ? <TaskHistoryList {...props} workspaceId={workspaceId} /> : null}
    </details>
  );
}
