import {
  DEFAULT_PRIORITY,
  HIGHEST_PRIORITY,
  LOWEST_PRIORITY,
  type TaskActivityState,
} from '@/shared/api/task-attributes-contract';

const PRIORITY_NOTES: Readonly<Partial<Record<number, string>>> = {
  [HIGHEST_PRIORITY]: 'a mais alta',
  [DEFAULT_PRIORITY]: 'padrão',
  [LOWEST_PRIORITY]: 'a mais baixa',
};

const ACTIVITY_STATE_TEXT: Readonly<Record<TaskActivityState, string>> = {
  active: 'Ativa',
  completed: 'Concluída',
  terminated: 'Encerrada',
};

/** A prioridade na tela: o número, com o que ele significa nas pontas da escala e no padrão. */
export function priorityText(priority: number): string {
  const note = PRIORITY_NOTES[priority];
  return note === undefined ? String(priority) : `${priority} (${note})`;
}

/** O estado da tarefa no ciclo de vida da atividade, na tela. */
export function activityStateText(state: TaskActivityState): string {
  return ACTIVITY_STATE_TEXT[state];
}
