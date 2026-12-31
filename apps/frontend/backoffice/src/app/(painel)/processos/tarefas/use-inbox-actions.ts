import { useState } from 'react';

import type { DecisionReceipt, TaskData } from '@/shared/api/task-contract';
import {
  type Reassignment,
  useReassignment,
} from '@/shared/process/use-reassignment';
import {
  type TaskCommandRequest,
  useTaskCommands,
} from '@/shared/process/use-task-commands';
import { decidedText } from '@/shared/process/use-task-to-decide';

import type { TaskRowHandlers } from './task-table';
import { type Prioritization, usePrioritization } from './use-prioritization';

/** O aviso da última ação que deu certo, ou o motivo da que não deu. */
export interface Feedback {
  readonly notice: string;
  readonly problem: string;
}

const NO_FEEDBACK: Feedback = { notice: '', problem: '' };

export interface InboxActions extends TaskRowHandlers {
  readonly feedback: Feedback;
  readonly busyTaskId: string | null;
  /** A tarefa na janela de decisão; `null` com a janela fechada. */
  readonly deciding: TaskData | null;
  readonly closeDecision: () => void;
  readonly finishDecision: (receipt: DecisionReceipt) => void;
  readonly reassignment: Reassignment;
  readonly prioritization: Prioritization;
}

export interface UseInboxActionsParams {
  readonly workspaceId: string;
  /** Lê a caixa de novo depois de cada ação, para mostrar quem está com cada tarefa agora. */
  readonly reload: () => void;
}

/**
 * O que a caixa faz com as tarefas: assumir, devolver, decidir, reatribuir e alterar a prioridade, com o aviso de cada
 * resultado.
 */
export function useInboxActions(params: UseInboxActionsParams): InboxActions {
  const { workspaceId, reload } = params;
  const commands = useTaskCommands(workspaceId);
  const [deciding, setDeciding] = useState<TaskData | null>(null);
  const [feedback, setFeedback] = useState<Feedback>(NO_FEEDBACK);

  function finishInDialog(notice: string) {
    setFeedback({ notice, problem: '' });
    reload();
  }

  const reassignment = useReassignment({
    workspaceId,
    onDone: finishInDialog,
    onStale: reload,
  });
  const prioritization = usePrioritization({
    workspaceId,
    onDone: finishInDialog,
    onStale: reload,
  });

  async function run(request: TaskCommandRequest): Promise<void> {
    setFeedback(NO_FEEDBACK);
    const outcome = await commands.run(request);
    setFeedback(
      outcome.ok
        ? { notice: outcome.message, problem: '' }
        : { notice: '', problem: outcome.message },
    );
    reload();
  }

  function finishDecision(receipt: DecisionReceipt) {
    if (deciding !== null) {
      const notice = `${deciding.subject}: ${decidedText(receipt)}`;
      setFeedback({ notice, problem: '' });
    }
    setDeciding(null);
    reload();
  }

  return {
    feedback,
    busyTaskId: commands.busyTaskId,
    deciding,
    closeDecision: () => setDeciding(null),
    finishDecision,
    reassignment,
    prioritization,
    onClaim: (task) => void run({ kind: 'claim', task }),
    onRelease: (task) => void run({ kind: 'release', task }),
    onDecide: (task) => {
      setFeedback(NO_FEEDBACK);
      setDeciding(task);
    },
    onReassign: reassignment.open,
    onPrioritize: prioritization.open,
  };
}
