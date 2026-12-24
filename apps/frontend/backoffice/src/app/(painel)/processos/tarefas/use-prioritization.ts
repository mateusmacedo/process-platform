import { useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { priorityText } from '@/shared/process/task-attributes-text';

/** A janela de alterar a prioridade: a tarefa nela, o pedido a caminho e a recusa do serviço, dentro da janela. */
export interface Prioritization {
  /** A tarefa na janela; `null` com a janela fechada. */
  readonly task: TaskData | null;
  readonly busy: boolean;
  /** Por que a última alteração não seguiu; vazio sem problema. */
  readonly problem: string;
  readonly open: (task: TaskData) => void;
  readonly close: () => void;
  readonly confirm: (priority: number) => Promise<void>;
}

export interface UsePrioritizationParams {
  readonly workspaceId: string;
  /** A alteração deu certo: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
}

/** Alterar a prioridade de uma tarefa do workspace pelo `task`, numa janela. */
export function usePrioritization(
  params: UsePrioritizationParams,
): Prioritization {
  const { workspaceId, onDone } = params;
  const { tasks: api } = usePanelApi();
  const [task, setTask] = useState<TaskData | null>(null);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState('');

  async function confirm(priority: number): Promise<void> {
    if (task === null) {
      return;
    }
    setProblem('');
    setBusy(true);
    const result = await api.prioritizeTask({
      workspaceId,
      taskId: task.taskId,
      idempotencyKey: crypto.randomUUID(),
      priority,
    });
    setBusy(false);
    if (!result.ok) {
      setProblem(`${task.stepName}: ${taskErrorMessage(result.error)}`);
      return;
    }
    const changed = priorityText(result.value.priority);
    setTask(null);
    onDone(`${task.stepName}: prioridade alterada para ${changed}.`);
  }

  return {
    task,
    busy,
    problem,
    open: (next) => {
      setProblem('');
      setTask(next);
    },
    close: () => setTask(null),
    confirm,
  };
}
