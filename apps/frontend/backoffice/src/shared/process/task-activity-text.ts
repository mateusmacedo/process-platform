import type { ActivityEntryData } from '@/shared/api/card-extras-contract';
import { isTaskPriority } from '@/shared/api/task-attributes-contract';

import { UNCHECKED_MARK } from './field-check';
import { priorityText } from './task-attributes-text';

const SYSTEM_ACTOR = 'system';
const UNKNOWN_TYPE_TEXT = 'Registro da tarefa';
const PRIORITIZED_TYPE = 'task.prioritized.v1';
const INHERITED_TYPE = 'task.inherited.v1';

const TEXT_BY_TYPE: Readonly<Record<string, string>> = {
  'task.opened.v1': 'Tarefa aberta',
  'task.assigned.v1': 'Responsável definido',
  'task.claimed.v1': 'Tarefa assumida',
  'task.unclaimed.v1': 'Tarefa devolvida',
  'task.released.v1': 'Tarefa liberada depois do bloqueio',
  'task.blocked.v1': 'Tarefa bloqueada',
  'task.decided.v1': 'Tarefa decidida',
  'task.expired.v1': 'Prazo vencido',
  'task.reopened.v1': 'Tarefa reaberta',
  'task.superseded.v1': 'Tarefa substituída',
  'task.closed.v1': 'Tarefa encerrada',
  [PRIORITIZED_TYPE]: 'Prioridade alterada',
  [INHERITED_TYPE]: 'Tarefa herdada da execução migrada',
};

/** O que liga o texto do tipo à prioridade que o registro traz. */
const PRIORITY_LEAD_BY_TYPE: Readonly<Partial<Record<string, string>>> = {
  [PRIORITIZED_TYPE]: ' para ',
  [INHERITED_TYPE]: ', com prioridade ',
};

/** A decisão que passou sem conferir algum campo na API leva a marca. */
function hasUncheckedFields({ body }: ActivityEntryData): boolean {
  const ids = body.uncheckedFields;
  return Array.isArray(ids) && ids.length > 0;
}

/**
 * O que o registro acrescenta ao texto do tipo dele: a prioridade nova, a herdada na migração ou a marca da decisão sem
 * conferência.
 */
function detailOf(entry: ActivityEntryData): string {
  const { type, body } = entry;
  const priorityLead = PRIORITY_LEAD_BY_TYPE[type];
  if (priorityLead !== undefined && isTaskPriority(body.priority)) {
    return `${priorityLead}${priorityText(body.priority)}`;
  }
  return hasUncheckedFields(entry) ? `. ${UNCHECKED_MARK}` : '';
}

/** O texto do registro do histórico da tarefa; o tipo que o painel não conhece vira o texto genérico. */
export function taskActivityText(entry: ActivityEntryData): string {
  const text = TEXT_BY_TYPE[entry.type] ?? UNKNOWN_TYPE_TEXT;
  return `${text}${detailOf(entry)}`;
}

export function isSystemActor(actor: string): boolean {
  return actor === SYSTEM_ACTOR;
}
