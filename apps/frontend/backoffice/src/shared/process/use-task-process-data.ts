import { useCallback, useEffect, useMemo, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import type { TaskProcessData } from '@/shared/api/task-process-data-contract';

/** A leitura dos dados do processo da tarefa aberta na janela. */
export type TaskProcessDataReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready'; readonly data: TaskProcessData }
  | { readonly kind: 'none' }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly retry: () => void;
    };

const LOADING = { kind: 'loading' } as const;
const NONE = { kind: 'none' } as const;

function readingOf(data: TaskProcessData | undefined): TaskProcessDataReading {
  return data === undefined ? NONE : { kind: 'ready', data };
}

export interface TaskProcessDataParams {
  readonly task: TaskData;
  readonly workspaceId: string;
}

/**
 * Os dados do processo da tarefa: os que ela já trouxe do detalhe ou, na que veio de uma lista ou de um comando, os do
 * detalhe, lido uma vez por tarefa e de novo a pedido quando a leitura falha.
 *
 * WHY: o que a tarefa trouxe fica guardado. A resposta de um comando devolve a mesma tarefa sem os dados, e trocar um
 * pelo outro os apagaria da tela.
 */
export function useTaskProcessData({
  task,
  workspaceId,
}: TaskProcessDataParams): TaskProcessDataReading {
  const { tasks: api } = usePanelApi();
  const { taskId } = task;
  const [brought] = useState(task.processData);
  const [reading, setReading] = useState<TaskProcessDataReading>(
    brought === undefined ? LOADING : readingOf(brought),
  );
  const [attempt, setAttempt] = useState(0);
  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  const pending = brought === undefined;
  const request = useMemo(
    () => ({ api, workspaceId, taskId, pending, attempt }),
    [api, workspaceId, taskId, pending, attempt],
  );

  useEffect(() => {
    if (!request.pending) {
      return;
    }
    let current = true;
    setReading(LOADING);
    void request.api
      .viewTask({ workspaceId: request.workspaceId, taskId: request.taskId })
      .then((result) => {
        if (!current) {
          return;
        }
        setReading(
          result.ok
            ? readingOf(result.value.processData)
            : {
                kind: 'failed',
                message: taskErrorMessage(result.error),
                retry,
              },
        );
      });
    return () => {
      current = false;
    };
  }, [request, retry]);

  return reading;
}
