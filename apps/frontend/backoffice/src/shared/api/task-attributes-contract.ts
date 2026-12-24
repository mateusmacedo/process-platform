import {
  isFilledText,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

/**
 * Onde a tarefa está no ciclo de vida de uma atividade do BPMN: ativa (aberta ou bloqueada pela pausa), concluída
 * (decidida) ou encerrada sem a decisão (superada, fechada ou vencida).
 */
export type TaskActivityState = 'active' | 'completed' | 'terminated';

const TASK_ACTIVITY_STATES: readonly TaskActivityState[] = [
  'active',
  'completed',
  'terminated',
];

export const HIGHEST_PRIORITY = 0;
export const DEFAULT_PRIORITY = 5;
export const LOWEST_PRIORITY = 10;

/** A escala das prioridades, da mais alta à mais baixa. */
export const TASK_PRIORITIES: readonly number[] = [
  0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
];

/** Os atributos de instância da tarefa do BPMN, como o `task` os devolve. */
export interface TaskAttributes {
  /** De 0, a mais alta, a 10, a mais baixa. */
  readonly priority: number;
  readonly activityState: TaskActivityState;
  /** O id de quem assumiu a tarefa, inclusive ao decidi-la; `null` enquanto ela está livre. */
  readonly actualOwner: string | null;
}

export function isTaskPriority(value: unknown): value is number {
  return typeof value === 'number' && TASK_PRIORITIES.includes(value);
}

/**
 * Lê os atributos de instância; `null` quando o estado do ciclo de vida sai do contrato. A prioridade fora da escala lê
 * como a padrão, como o `task` lê a tarefa gravada antes do campo.
 */
export function toTaskAttributes(value: UnknownRecord): TaskAttributes | null {
  const activityState = knownOption({
    value: value.activityState,
    options: TASK_ACTIVITY_STATES,
  });
  if (activityState === undefined) {
    return null;
  }
  const { priority, actualOwner } = value;
  return {
    priority: isTaskPriority(priority) ? priority : DEFAULT_PRIORITY,
    activityState,
    actualOwner: isFilledText(actualOwner) ? actualOwner : null,
  };
}
