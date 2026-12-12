import { useState } from 'react';

import type { TaskAssignee, TaskData } from '@/shared/api/task-contract';

import { useTaskCommands } from './use-task-commands';

/** A janela de reatribuir: a tarefa nela, o pedido a caminho e a recusa do serviço, que fica dentro da janela. */
export interface Reassignment {
  /** A tarefa na janela; `null` com a janela fechada. */
  readonly task: TaskData | null;
  readonly busy: boolean;
  /** Por que a última reatribuição não seguiu; vazio sem problema. */
  readonly problem: string;
  readonly open: (task: TaskData) => void;
  readonly close: () => void;
  readonly confirm: (assignee: TaskAssignee) => Promise<void>;
}

export interface UseReassignmentParams {
  readonly workspaceId: string;
  /** A reatribuição deu certo: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
}

/** Reatribuir uma tarefa do workspace pelo `task`, numa janela, para a caixa, o cartão e a visão "Etapas". */
export function useReassignment(params: UseReassignmentParams): Reassignment {
  const { workspaceId, onDone } = params;
  const commands = useTaskCommands(workspaceId);
  const [task, setTask] = useState<TaskData | null>(null);
  const [problem, setProblem] = useState('');

  async function confirm(assignee: TaskAssignee): Promise<void> {
    if (task === null) {
      return;
    }
    setProblem('');
    const outcome = await commands.run({ kind: 'assign', task, assignee });
    if (!outcome.ok) {
      setProblem(outcome.message);
      return;
    }
    setTask(null);
    onDone(outcome.message);
  }

  return {
    task,
    busy: commands.busyTaskId !== null,
    problem,
    open: (next) => {
      setProblem('');
      setTask(next);
    },
    close: () => setTask(null),
    confirm,
  };
}
