import {
  isRecord,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import { formatFullDate } from './due';

/** Os nomes que o fato guarda só pelo id, como a tela os conhece agora. */
export interface FactNames {
  readonly lane: (columnId: string) => string | undefined;
  readonly cardType: (typeId: string) => string | undefined;
  readonly person: (personId: string) => string | undefined;
  /** O rótulo do campo do tipo do card, pelo nome que o fato guarda. */
  readonly field: (name: string) => string | undefined;
}

export interface FactTextParams {
  /** Tipo do fato, como `card.moved.v1`. */
  readonly type: string;
  /** Corpo do fato como o serviço gravou, com ids. */
  readonly body: UnknownRecord;
  readonly names: FactNames;
}

const DEFAULT_TYPE_NAME = 'Cartão';
const REMOVED_LANE = 'uma coluna removida';
const REMOVED_TYPE = 'um tipo removido';
const UNKNOWN_FACT = 'Mudança registrada.';

function text(body: UnknownRecord, key: string): string {
  return optionalText(body[key]) ?? '';
}

function count(body: UnknownRecord, key: string): number {
  const value = body[key];
  return typeof value === 'number' ? value : 0;
}

function titleOf(value: unknown): string | undefined {
  return isRecord(value) ? optionalText(value.title) : undefined;
}

function namesOf(value: unknown): string[] {
  const names: string[] = [];
  if (!Array.isArray(value)) {
    return names;
  }
  for (const item of value) {
    const name = isRecord(item) ? optionalText(item.name) : optionalText(item);
    if (name !== undefined) {
      names.push(name);
    }
  }
  return names;
}

function plural(count: number, one: string, many: string): string {
  return count === 1 ? one : many;
}

function labelsText(body: UnknownRecord): string {
  const added = namesOf(body.added);
  const removed = namesOf(body.removed);
  const parts: string[] = [];
  if (added.length > 0) {
    const what = plural(
      added.length,
      'Etiqueta incluída',
      'Etiquetas incluídas',
    );
    parts.push(`${what}: ${added.join(', ')}`);
  }
  if (removed.length > 0) {
    const what = plural(
      removed.length,
      'Etiqueta removida',
      'Etiquetas removidas',
    );
    parts.push(`${what}: ${removed.join(', ')}`);
  }
  if (parts.length === 0) {
    return 'Etiquetas alteradas.';
  }
  return `${parts.join('. ')}.`;
}

function parentText(body: UnknownRecord): string {
  const from = titleOf(body.from);
  const to = titleOf(body.to);
  if (from && to) {
    return `Card pai trocado de ${from} para ${to}.`;
  }
  if (to) {
    return `Ligado ao card pai ${to}.`;
  }
  return from ? `Desligado do card pai ${from}.` : 'Desligado do card pai.';
}

function relationText(body: UnknownRecord): string {
  const related = isRecord(body.related) ? body.related : {};
  const card = `${text(related, 'code')} ${text(related, 'title')}`.trim();
  const board = text(related, 'boardName');
  return board === '' ? card : `${card} (${board})`;
}

function checklistText(body: UnknownRecord): string {
  const total = count(body, 'total');
  if (total === 0) {
    return 'Checklist esvaziado.';
  }
  return `Checklist com ${count(body, 'done')} de ${total} itens feitos.`;
}

function fieldsText(body: UnknownRecord, names: FactNames): string {
  const fields = namesOf(body.fields);
  const titles: string[] = [];
  for (const name of fields) {
    titles.push(names.field(name) ?? name);
  }
  const what = plural(fields.length, 'Campo alterado', 'Campos alterados');
  return fields.length === 0
    ? 'Campos alterados.'
    : `${what}: ${titles.join(', ')}.`;
}

interface LaneParams {
  readonly body: UnknownRecord;
  readonly key: string;
  readonly names: FactNames;
}

function laneName(params: LaneParams): string {
  const { body, key, names } = params;
  return names.lane(text(body, key)) ?? REMOVED_LANE;
}

function movedText(body: UnknownRecord, names: FactNames): string {
  const to = laneName({ body, key: 'toColumnId', names });
  if (text(body, 'fromColumnId') === text(body, 'toColumnId')) {
    return `Mudou de lugar em ${to}.`;
  }
  return `Movido de ${laneName({ body, key: 'fromColumnId', names })} para ${to}.`;
}

function archiveText(body: UnknownRecord): string {
  const root = titleOf(body.with);
  return root ? `Arquivado junto com ${root}.` : 'Arquivado.';
}

function restoreText(body: UnknownRecord, names: FactNames): string {
  const lane = laneName({ body, key: 'columnId', names });
  const root = titleOf(body.with);
  return root
    ? `Restaurado em ${lane} junto com ${root}.`
    : `Restaurado em ${lane}.`;
}

function assignedText(body: UnknownRecord, names: FactNames): string {
  const name = text(body, 'name') || names.person(text(body, 'personId'));
  return name ? `Responsável: ${name}.` : 'Responsável definido.';
}

function typeText(body: UnknownRecord, names: FactNames): string {
  const name = names.cardType(text(body, 'typeId')) ?? REMOVED_TYPE;
  return `Tipo alterado para ${name}.`;
}

function copiedText(body: UnknownRecord): string {
  const original = `${text(body, 'fromCode')} ${titleOf(body.from) ?? ''}`;
  const name = original.trim();
  return name === '' ? 'Duplicado de outro card.' : `Duplicado de ${name}.`;
}

type FactWriter = (body: UnknownRecord, names: FactNames) => string;

/** A frase de cada tipo de fato do histórico do card, pelo nome do contrato. */
const FACT_WRITERS: Readonly<Record<string, FactWriter>> = {
  'card.created.v1': (body, names) =>
    `Criado em ${laneName({ body, key: 'columnId', names })}.`,
  'card.retitled.v1': (body) =>
    `Título alterado para "${text(body, 'title')}".`,
  'card.description-changed.v1': () => 'Descrição alterada.',
  'card.moved.v1': movedText,
  'card.wip-limit-exceeded.v1': (body, names) =>
    `Entrou em ${laneName({ body, key: 'columnId', names })} acima do limite da coluna (${count(body, 'occupancy')} de ${count(body, 'limit')}).`,
  'card.type-changed.v1': typeText,
  'card.type-cleared.v1': () => `Tipo alterado para ${DEFAULT_TYPE_NAME}.`,
  'card.fields-changed.v1': fieldsText,
  'card.labels-changed.v1': labelsText,
  'card.due-changed.v1': (body) =>
    `Prazo definido para ${formatFullDate(text(body, 'due'))}.`,
  'card.due-cleared.v1': () => 'Prazo retirado.',
  'card.due-completed.v1': () => 'Prazo marcado como cumprido.',
  'card.due-reopened.v1': () => 'Prazo marcado como não cumprido.',
  'card.assigned.v1': assignedText,
  'card.unassigned.v1': () => 'Responsável retirado.',
  'card.checklist-changed.v1': checklistText,
  'card.checklist-item-converted.v1': (body) =>
    `Item "${text(body, 'text')}" do checklist convertido em card filho.`,
  'card.attachment-added.v1': (body) =>
    `Anexo ${text(body, 'name')} adicionado.`,
  'card.attachment-removed.v1': (body) =>
    `Anexo ${text(body, 'name')} removido.`,
  'card.parent-changed.v1': parentText,
  'card.blocker-added.v1': (body) =>
    `Passou a ser bloqueado por ${titleOf(body.blocker) ?? 'um card'}.`,
  'card.blocker-removed.v1': (body) =>
    `Deixou de ser bloqueado por ${titleOf(body.blocker) ?? 'um card'}.`,
  'card.relation-added.v1': (body) =>
    `Passou a se relacionar com ${relationText(body)}.`,
  'card.relation-removed.v1': (body) =>
    `Deixou de se relacionar com ${relationText(body)}.`,
  'card.archived.v1': archiveText,
  'card.restored.v1': restoreText,
  'card.copied.v1': copiedText,
};

/**
 * O registro do histórico do serviço em uma frase, para a lista do painel: o corpo do fato traz ids, e os nomes de
 * coluna, de tipo e de pessoa vêm do que a tela conhece agora. O fato que o painel não conhece vira uma frase neutra.
 */
export function factText(params: FactTextParams): string {
  const { type, body, names } = params;
  if (!Object.hasOwn(FACT_WRITERS, type)) {
    return UNKNOWN_FACT;
  }
  return FACT_WRITERS[type](body, names);
}
