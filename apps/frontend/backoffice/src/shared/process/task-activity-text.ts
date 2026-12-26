import type { ActivityEntryData } from '@/shared/api/card-extras-contract';
import { isTaskPriority } from '@/shared/api/task-attributes-contract';

import { UNCHECKED_MARK } from './field-check';
import { COMPLETION_CONDITION, DISMISSED_TASK_TEXT } from './repetition-text';
import { isFilledText } from './stored-values';
import { priorityText } from './task-attributes-text';

const SYSTEM_ACTOR = 'system';
const UNKNOWN_TYPE_TEXT = 'Registro da tarefa';
const ASSIGNED_TYPE = 'task.assigned.v1';
const PRIORITIZED_TYPE = 'task.prioritized.v1';
const INHERITED_TYPE = 'task.inherited.v1';
const SUPERSEDED_TYPE = 'task.superseded.v1';

/** A chave com que o `task` grava qualquer membro; as outras levam o tipo e o id, como `GROUP#<id>`. */
const ANYONE_KEY = 'ANYONE';

const TEXT_BY_TYPE: Readonly<Record<string, string>> = {
  'task.opened.v1': 'Tarefa aberta',
  [ASSIGNED_TYPE]: 'Responsável definido',
  'task.claimed.v1': 'Tarefa assumida',
  'task.unclaimed.v1': 'Tarefa devolvida',
  'task.released.v1': 'Tarefa liberada depois do bloqueio',
  'task.blocked.v1': 'Tarefa bloqueada',
  'task.decided.v1': 'Tarefa decidida',
  'task.expired.v1': 'Prazo vencido',
  'task.reopened.v1': 'Tarefa reaberta',
  [SUPERSEDED_TYPE]: 'Tarefa substituída',
  'task.closed.v1': 'Tarefa encerrada',
  [PRIORITIZED_TYPE]: 'Prioridade alterada',
  [INHERITED_TYPE]: 'Tarefa herdada da execução migrada',
};

/** O que liga o texto do tipo à prioridade que o registro traz. */
const PRIORITY_LEAD_BY_TYPE: Readonly<Partial<Record<string, string>>> = {
  [PRIORITIZED_TYPE]: ' para ',
  [INHERITED_TYPE]: ', com prioridade ',
};

/** O que liga o texto do tipo aos candidatos que o registro traz. */
const CANDIDATES_LEAD_BY_TYPE: Readonly<Partial<Record<string, string>>> = {
  [ASSIGNED_TYPE]: ': ',
  [INHERITED_TYPE]: ', para ',
};

function priorityDetail({ type, body }: ActivityEntryData): string {
  const lead = PRIORITY_LEAD_BY_TYPE[type];
  if (lead === undefined || !isTaskPriority(body.priority)) {
    return '';
  }
  return `${lead}${priorityText(body.priority)}`;
}

/**
 * As chaves dos candidatos no registro; nenhuma quando ele não as traz.
 *
 * NOTE: o registro gravado quando a tarefa tinha um responsável só traz uma chave, em `assignee`.
 */
function candidateKeysOf({ body }: ActivityEntryData): readonly unknown[] {
  if (Array.isArray(body.candidates)) {
    return body.candidates;
  }
  return isFilledText(body.assignee) ? [body.assignee] : [];
}

function candidatesDetail(entry: ActivityEntryData): string {
  const lead = CANDIDATES_LEAD_BY_TYPE[entry.type];
  const keys = candidateKeysOf(entry);
  if (lead === undefined || keys.length === 0) {
    return '';
  }
  if (keys.includes(ANYONE_KEY)) {
    return `${lead}qualquer membro`;
  }
  const noun = keys.length === 1 ? 'candidato' : 'candidatos';
  return `${lead}${keys.length} ${noun}`;
}

/** A decisão que passou sem conferir algum campo na API leva a marca. */
function uncheckedDetail({ body }: ActivityEntryData): string {
  const ids = body.uncheckedFields;
  const unchecked = Array.isArray(ids) && ids.length > 0;
  return unchecked ? `. ${UNCHECKED_MARK}` : '';
}

/** O texto do tipo; a tarefa que a condição de conclusão dispensou se distingue da que o processo deixou para trás. */
function typeText({ type, body }: ActivityEntryData): string {
  if (type === SUPERSEDED_TYPE && body.reason === COMPLETION_CONDITION) {
    return DISMISSED_TASK_TEXT;
  }
  return TEXT_BY_TYPE[type] ?? UNKNOWN_TYPE_TEXT;
}

/**
 * O texto do registro do histórico da tarefa, com o que ele acrescenta ao tipo: a prioridade, para quantos candidatos a
 * tarefa ficou e a marca da decisão sem conferência. O tipo que o painel não conhece vira o texto genérico.
 */
export function taskActivityText(entry: ActivityEntryData): string {
  const details = [
    priorityDetail(entry),
    candidatesDetail(entry),
    uncheckedDetail(entry),
  ];
  return `${typeText(entry)}${details.join('')}`;
}

export function isSystemActor(actor: string): boolean {
  return actor === SYSTEM_ACTOR;
}
