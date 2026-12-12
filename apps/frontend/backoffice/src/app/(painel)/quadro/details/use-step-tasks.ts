import { useEffect, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { RunActivation, RunData } from '@/shared/api/run-contract';
import type { TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { eligibilityOf, type TaskViewer } from '@/shared/process/task-handling';

/**
 * A tarefa de uma etapa em curso: em leitura, escondida (o `task` responde `404` a quem não responde por ela nem
 * distribui as tarefas), a falha da leitura, ou pronta.
 */
export type StepTaskReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'hidden' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly task: TaskData };

const LOADING: StepTaskReading = { kind: 'loading' };
const HIDDEN: StepTaskReading = { kind: 'hidden' };
const NOT_FOUND = 404;

export interface UseStepTasksParams {
  readonly workspaceId: string;
  /** As etapas em curso da execução; uma lista nova (a execução relida) lê as tarefas de novo. */
  readonly activations: readonly RunActivation[];
}

/** As tarefas das etapas em curso que esperam uma pessoa, lidas do `task` pelo id, cada uma por si. */
export function useStepTasks(
  params: UseStepTasksParams,
): ReadonlyMap<string, StepTaskReading> {
  const { workspaceId, activations } = params;
  const { tasks: api } = usePanelApi();
  const [readings, setReadings] = useState<
    ReadonlyMap<string, StepTaskReading>
  >(new Map());

  useEffect(() => {
    let current = true;
    const taskIds: string[] = [];
    for (const activation of activations) {
      if (activation.taskId !== null) {
        taskIds.push(activation.taskId);
      }
    }
    for (const taskId of taskIds) {
      void api.viewTask({ workspaceId, taskId }).then((result) => {
        if (!current) {
          return;
        }
        let reading: StepTaskReading = HIDDEN;
        if (result.ok) {
          reading = { kind: 'ready', task: result.value };
        } else if (result.error.status !== NOT_FOUND) {
          reading = { kind: 'failed', message: taskErrorMessage(result.error) };
        }
        setReadings((before) => new Map(before).set(taskId, reading));
      });
    }
    return () => {
      current = false;
    };
  }, [api, workspaceId, activations]);

  return readings;
}

export interface StepTaskParams {
  readonly readings: ReadonlyMap<string, StepTaskReading>;
  readonly taskId: string;
}

/** A leitura da tarefa da etapa; em leitura enquanto ela não voltou. */
export function stepTask({
  readings,
  taskId,
}: StepTaskParams): StepTaskReading {
  return readings.get(taskId) ?? LOADING;
}

export interface RespondsParams {
  readonly run: RunData | null;
  readonly readings: ReadonlyMap<string, StepTaskReading>;
  readonly viewer: TaskViewer;
}

/**
 * Se quem olha responde por alguma etapa da execução que espera uma pessoa (E1: a pessoa dela, o papel dela ou
 * qualquer membro); `undefined` enquanto alguma leitura não voltou ou falhou, e a tela segue a permissão.
 */
export function respondsToAStep({
  run,
  readings,
  viewer,
}: RespondsParams): boolean | undefined {
  if (run === null) {
    return undefined;
  }
  let unknown = false;
  for (const activation of run.activations) {
    if (activation.waiting !== 'person' || activation.taskId === null) {
      continue;
    }
    const reading = stepTask({ readings, taskId: activation.taskId });
    if (reading.kind === 'ready') {
      if (eligibilityOf({ task: reading.task, viewer }) !== 'not-eligible') {
        return true;
      }
    } else if (reading.kind !== 'hidden') {
      unknown = true;
    }
  }
  return unknown ? undefined : false;
}
