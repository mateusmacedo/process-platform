import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';

import type { TaskViewer } from './task-handling';
import {
  useWorkspaceDirectory,
  type WorkspaceDirectory,
} from './workspace-directory';

/** Quem olha as tarefas e a lista do espaço que dá o nome de cada candidato, quando já foi lida. */
export interface TaskViewerReading {
  readonly viewer: TaskViewer;
  readonly directory: WorkspaceDirectory | null;
}

/**
 * A pessoa logada diante das tarefas do workspace ativo: o id dela e as permissões de tarefa (usar o hook começa a
 * leitura da lista do espaço, dentro do provedor dela).
 */
export function useTaskViewer(): TaskViewerReading {
  const session = useOptionalSession();
  const reading = useWorkspaceDirectory();
  return {
    viewer: {
      personId: session?.user?.personId,
      completes: sessionAllows({ session, permission: 'tasks:complete' }),
      assigns: sessionAllows({ session, permission: 'tasks:assign' }),
    },
    directory: reading.kind === 'ready' ? reading.directory : null,
  };
}
