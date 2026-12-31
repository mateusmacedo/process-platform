import { useState } from 'react';

import type { ApiError } from '@/shared/api/api-result';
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
  /** A recusa diz que a tarefa mudou: a tela lê a lista de novo. */
  readonly onStale?: () => void;
}

const PRECONDITION_FAILED = 412;

/** Alterar a prioridade de uma tarefa do workspace pelo `task`, numa janela. */
export function usePrioritization(
  params: UsePrioritizationParams,
): Prioritization {
  const { workspaceId, onDone, onStale } = params;
  const { tasks: api } = usePanelApi();
  const [task, setTask] = useState<TaskData | null>(null);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState('');

  /** WHY: sem a tarefa relida, a nova tentativa mandaria a revisão velha para sempre. */
  async function refusalText(refused: TaskData, error: ApiError) {
    const text = `${refused.subject}: ${taskErrorMessage(error)}`;
    if (error.status !== PRECONDITION_FAILED) {
      return text;
    }
    const read = await api.viewTask({ workspaceId, taskId: refused.taskId });
    onStale?.();
    if (!read.ok) {
      return text;
    }
    setTask(read.value);
    return `${text} Prioridade atual: ${priorityText(read.value.priority)}.`;
  }

  async function confirm(priority: number): Promise<void> {
    if (task === null) {
      return;
    }
    setProblem('');
    setBusy(true);
    const result = await api.prioritizeTask({
      workspaceId,
      taskId: task.taskId,
      revision: task.revision,
      idempotencyKey: crypto.randomUUID(),
      priority,
    });
    if (!result.ok) {
      setProblem(await refusalText(task, result.error));
      setBusy(false);
      return;
    }
    setBusy(false);
    const changed = priorityText(result.value.priority);
    setTask(null);
    onDone(`${task.subject}: prioridade alterada para ${changed}.`);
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
