import { useState } from 'react';

import type { TaskCandidate } from '@/shared/api/task-candidates-contract';
import type { TaskData } from '@/shared/api/task-contract';

import { useTaskCommands } from './use-task-commands';

/** A janela de reatribuir: a tarefa nela, o pedido a caminho e a recusa do serviço, que fica dentro da janela. */
export interface Reassignment {
  /** A tarefa na janela; `null` com a janela fechada. */
  readonly task: TaskData | null;
  readonly busy: boolean;
  /** Por que a última reatribuição não seguiu; vazio sem problema. */
  readonly problem: string;
  /** O id de cada pessoa recusada na última reatribuição, por não participar do espaço. */
  readonly refused: readonly string[];
  readonly open: (task: TaskData) => void;
  readonly close: () => void;
  readonly confirm: (candidates: readonly TaskCandidate[]) => Promise<void>;
}

export interface UseReassignmentParams {
  readonly workspaceId: string;
  /** A reatribuição deu certo: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
}

/** A recusa da última reatribuição: o motivo e as pessoas que o causaram. */
interface Refusal {
  readonly problem: string;
  readonly refused: readonly string[];
}

const NO_REFUSAL: Refusal = { problem: '', refused: [] };

/** Reatribuir uma tarefa do workspace pelo `task`, numa janela, para a caixa, o cartão e a visão "Etapas". */
export function useReassignment(params: UseReassignmentParams): Reassignment {
  const { workspaceId, onDone } = params;
  const commands = useTaskCommands(workspaceId);
  const [task, setTask] = useState<TaskData | null>(null);
  const [refusal, setRefusal] = useState<Refusal>(NO_REFUSAL);

  async function confirm(candidates: readonly TaskCandidate[]): Promise<void> {
    if (task === null) {
      return;
    }
    setRefusal(NO_REFUSAL);
    const outcome = await commands.run({ kind: 'assign', task, candidates });
    if (!outcome.ok) {
      setRefusal({ problem: outcome.message, refused: outcome.refusedPeople });
      return;
    }
    setTask(null);
    onDone(outcome.message);
  }

  return {
    ...refusal,
    task,
    busy: commands.busyTaskId !== null,
    open: (next) => {
      setRefusal(NO_REFUSAL);
      setTask(next);
    },
    close: () => setTask(null),
    confirm,
  };
}
