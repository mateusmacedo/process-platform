import type { ActivityEntryData } from '@/shared/api/card-extras-contract';

import { UNCHECKED_MARK } from './field-check';

const SYSTEM_ACTOR = 'system';
const UNKNOWN_TYPE_TEXT = 'Registro da tarefa';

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
};

/** A decisão que passou sem conferir algum campo na API leva a marca. */
function hasUncheckedFields({ body }: ActivityEntryData): boolean {
  const ids = body.uncheckedFields;
  return Array.isArray(ids) && ids.length > 0;
}

/** O texto do registro do histórico da tarefa; o tipo que o painel não conhece vira o texto genérico. */
export function taskActivityText(entry: ActivityEntryData): string {
  const text = TEXT_BY_TYPE[entry.type] ?? UNKNOWN_TYPE_TEXT;
  return hasUncheckedFields(entry) ? `${text}. ${UNCHECKED_MARK}` : text;
}

export function isSystemActor(actor: string): boolean {
  return actor === SYSTEM_ACTOR;
}
