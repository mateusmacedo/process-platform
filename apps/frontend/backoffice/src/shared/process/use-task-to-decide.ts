import { useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { DecisionReceipt, TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';

/** O texto que a tela mostra depois que a decisão foi gravada. */
export function decidedText(receipt: DecisionReceipt): string {
  if (receipt.state === 'open') {
    return 'Exceção acionada. A etapa continua aberta, e um caminho a mais começou.';
  }
  return 'Decisão gravada. O processo segue em instantes.';
}

/** A tarefa aberta na janela de decisão, lida do `task` quando a pessoa pede, e o motivo de uma leitura que falhou. */
export interface TaskToDecide {
  readonly task: TaskData | null;
  readonly opening: boolean;
  readonly problem: string | null;
  /** Lê a tarefa e abre a janela de decisão. */
  readonly open: (taskId: string) => void;
  readonly close: () => void;
}

/**
 * Abre a janela de decisão de uma etapa a partir do id da tarefa, lendo a tarefa do serviço `task` (os campos, os
 * caminhos, as exceções e a recusa anterior do processo).
 */
export function useTaskToDecide(workspaceId: string): TaskToDecide {
  const { tasks: api } = usePanelApi();
  const [task, setTask] = useState<TaskData | null>(null);
  const [opening, setOpening] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  function open(taskId: string) {
    setOpening(true);
    setProblem(null);
    void api.viewTask({ workspaceId, taskId }).then((result) => {
      setOpening(false);
      if (result.ok) {
        setTask(result.value);
      } else {
        setProblem(taskErrorMessage(result.error));
      }
    });
  }

  return {
    task,
    opening,
    problem,
    open,
    close: () => setTask(null),
  };
}
