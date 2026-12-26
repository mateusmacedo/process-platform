import { milestoneRefusalText } from '@/shared/process/milestone-refusals';
import { isStartEventKind, startedBy } from '@/shared/process/start-text';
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

interface BodyField {
  readonly body: UnknownRecord;
  readonly key: string;
}

/** O fato como o serviço gravou e os nomes que a tela conhece agora. */
interface FactContext {
  readonly body: UnknownRecord;
  readonly names: FactNames;
}

function text({ body, key }: BodyField): string {
  return optionalText(body[key]) ?? '';
}

function count({ body, key }: BodyField): number {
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

interface PluralParams {
  readonly count: number;
  readonly one: string;
  readonly many: string;
}

function plural({ count, one, many }: PluralParams): string {
  return count === 1 ? one : many;
}

function labelsText(body: UnknownRecord): string {
  const added = namesOf(body.added);
  const removed = namesOf(body.removed);
  const parts: string[] = [];
  if (added.length > 0) {
    const what = plural({
      count: added.length,
      one: 'Etiqueta incluída',
      many: 'Etiquetas incluídas',
    });
    parts.push(`${what}: ${added.join(', ')}`);
  }
  if (removed.length > 0) {
    const what = plural({
      count: removed.length,
      one: 'Etiqueta removida',
      many: 'Etiquetas removidas',
    });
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
  const card =
    `${text({ body: related, key: 'code' })} ${text({ body: related, key: 'title' })}`.trim();
  const board = text({ body: related, key: 'boardName' });
  return board === '' ? card : `${card} (${board})`;
}

function checklistText(body: UnknownRecord): string {
  const total = count({ body, key: 'total' });
  if (total === 0) {
    return 'Checklist esvaziado.';
  }
  return `Checklist com ${count({ body, key: 'done' })} de ${total} itens feitos.`;
}

function fieldsText({ body, names }: FactContext): string {
  const fields = namesOf(body.fields);
  const titles: string[] = [];
  for (const name of fields) {
    titles.push(names.field(name) ?? name);
  }
  const what = plural({
    count: fields.length,
    one: 'Campo alterado',
    many: 'Campos alterados',
  });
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
  return names.lane(text({ body, key })) ?? REMOVED_LANE;
}

function movedText({ body, names }: FactContext): string {
  const to = laneName({ body, key: 'toColumnId', names });
  if (
    text({ body, key: 'fromColumnId' }) === text({ body, key: 'toColumnId' })
  ) {
    return `Mudou de lugar em ${to}.`;
  }
  return `Movido de ${laneName({ body, key: 'fromColumnId', names })} para ${to}.`;
}

function archiveText(body: UnknownRecord): string {
  const root = titleOf(body.with);
  return root ? `Arquivado junto com ${root}.` : 'Arquivado.';
}

function restoreText({ body, names }: FactContext): string {
  const lane = laneName({ body, key: 'columnId', names });
  const root = titleOf(body.with);
  return root
    ? `Restaurado em ${lane} junto com ${root}.`
    : `Restaurado em ${lane}.`;
}

function assignedText({ body, names }: FactContext): string {
  const name =
    text({ body, key: 'name' }) ||
    names.person(text({ body, key: 'personId' }));
  return name ? `Responsável: ${name}.` : 'Responsável definido.';
}

function typeText({ body, names }: FactContext): string {
  const name = names.cardType(text({ body, key: 'typeId' })) ?? REMOVED_TYPE;
  return `Tipo alterado para ${name}.`;
}

function copiedText(body: UnknownRecord): string {
  const original = `${text({ body, key: 'fromCode' })} ${titleOf(body.from) ?? ''}`;
  const name = original.trim();
  return name === '' ? 'Duplicado de outro card.' : `Duplicado de ${name}.`;
}

function wipExceededText({ body, names }: FactContext): string {
  const lane = laneName({ body, key: 'columnId', names });
  const occupancy = count({ body, key: 'occupancy' });
  const limit = count({ body, key: 'limit' });
  return `Entrou em ${lane} acima do limite da coluna (${occupancy} de ${limit}).`;
}

function waitLane({ body, names }: FactContext): string {
  return laneName({ body, key: 'columnId', names });
}

function waitEndedText(fact: FactContext): string {
  const lane = waitLane(fact);
  const outcome = text({ body: fact.body, key: 'outcome' });
  const milestone = text({ body: fact.body, key: 'milestone' });
  if (outcome === 'admitted') {
    return `Entrou em ${lane} pelo marco "${milestone}", quando a vaga abriu.`;
  }
  if (outcome === 'run_closed') {
    return `A espera por vaga em ${lane} acabou com o fim do processo.`;
  }
  if (outcome === 'superseded') {
    return `A espera por vaga em ${lane} foi trocada por outro marco do processo.`;
  }
  const reason = milestoneRefusalText(outcome);
  return reason
    ? `A espera por vaga em ${lane} acabou: ${reason}.`
    : `A espera por vaga em ${lane} acabou.`;
}

const SWAP_REFUSALS: Readonly<Record<string, string>> = {
  reservation_not_held: 'o cartão não está reservado para ela',
  milestones_unmapped:
    'a nova versão do processo tem marcos sem coluna neste quadro',
  delegated_step: 'uma etapa delegada ainda está aberta',
  card_not_found: 'o cartão não existe mais',
};

function runSwappedText(body: UnknownRecord): string {
  if (text({ body, key: 'result' }) === 'swapped') {
    return 'Execução migrada para a nova versão do processo.';
  }
  const reason = text({ body, key: 'reason' });
  const cause = Object.hasOwn(SWAP_REFUSALS, reason)
    ? SWAP_REFUSALS[reason]
    : 'o motivo não foi informado';
  return `A migração da execução foi recusada: ${cause}.`;
}

function milestoneAnsweredText({ body, names }: FactContext): string {
  const lane = laneName({ body, key: 'columnId', names });
  const milestone = text({ body, key: 'milestone' });
  if (text({ body, key: 'result' }) !== 'refused') {
    return `O marco "${milestone}" deixou o cartão em ${lane}.`;
  }
  const reason = milestoneRefusalText(text({ body, key: 'reason' }));
  const refusal = `O marco "${milestone}" não levou o cartão para ${lane}`;
  return reason ? `${refusal}: ${reason}.` : `${refusal}.`;
}

/** O pedido de início; o de um evento diz o que o disparou, e a carga dele não aparece no histórico. */
function startRequestedText({ start }: UnknownRecord): string {
  const kind = isRecord(start) ? start.kind : undefined;
  const event = isStartEventKind(kind) ? { kind } : undefined;
  return `Execução do processo solicitada${startedBy({ event })}.`;
}

type FactWriter = (fact: FactContext) => string;

/** A frase de cada tipo de fato do histórico do card, pelo nome do contrato. */
const FACT_WRITERS: Readonly<Record<string, FactWriter>> = {
  'card.created.v1': ({ body, names }) =>
    `Criado em ${laneName({ body, key: 'columnId', names })}.`,
  'card.retitled.v1': ({ body }) =>
    `Título alterado para "${text({ body, key: 'title' })}".`,
  'card.description-changed.v1': () => 'Descrição alterada.',
  'card.moved.v1': movedText,
  'card.wip-limit-exceeded.v1': wipExceededText,
  'card.capacity-wait-started.v1': (fact) =>
    `Passou a esperar vaga em ${waitLane(fact)} para o marco "${text({ body: fact.body, key: 'milestone' })}".`,
  'card.capacity-wait-joined.v1': (fact) =>
    `O marco "${text({ body: fact.body, key: 'milestone' })}" entrou na espera por vaga já aberta em ${waitLane(fact)}.`,
  'card.capacity-wait-expired.v1': (fact) =>
    `A vaga em ${waitLane(fact)} não abriu no prazo do marco "${text({ body: fact.body, key: 'milestone' })}".`,
  'card.capacity-wait-retried.v1': (fact) =>
    `A espera por vaga em ${waitLane(fact)} voltou à fila, com prazo novo.`,
  'card.capacity-wait-ended.v1': waitEndedText,
  'run.start-requested.v1': ({ body }) => startRequestedText(body),
  'card.milestone-applied.v1': milestoneAnsweredText,
  'card.type-changed.v1': typeText,
  'card.type-cleared.v1': () => `Tipo alterado para ${DEFAULT_TYPE_NAME}.`,
  'card.fields-changed.v1': fieldsText,
  'card.labels-changed.v1': ({ body }) => labelsText(body),
  'card.due-changed.v1': ({ body }) =>
    `Prazo definido para ${formatFullDate(text({ body, key: 'due' }))}.`,
  'card.due-cleared.v1': () => 'Prazo retirado.',
  'card.due-completed.v1': () => 'Prazo marcado como cumprido.',
  'card.due-reopened.v1': () => 'Prazo marcado como não cumprido.',
  'card.assigned.v1': assignedText,
  'card.unassigned.v1': () => 'Responsável retirado.',
  'card.checklist-changed.v1': ({ body }) => checklistText(body),
  'card.checklist-item-converted.v1': ({ body }) =>
    `Item "${text({ body, key: 'text' })}" do checklist convertido em card filho.`,
  'card.attachment-added.v1': ({ body }) =>
    `Anexo ${text({ body, key: 'name' })} adicionado.`,
  'card.attachment-removed.v1': ({ body }) =>
    `Anexo ${text({ body, key: 'name' })} removido.`,
  'card.parent-changed.v1': ({ body }) => parentText(body),
  'card.blocker-added.v1': ({ body }) =>
    `Passou a ser bloqueado por ${titleOf(body.blocker) ?? 'um card'}.`,
  'card.blocker-removed.v1': ({ body }) =>
    `Deixou de ser bloqueado por ${titleOf(body.blocker) ?? 'um card'}.`,
  'card.relation-added.v1': ({ body }) =>
    `Passou a se relacionar com ${relationText(body)}.`,
  'card.relation-removed.v1': ({ body }) =>
    `Deixou de se relacionar com ${relationText(body)}.`,
  'card.archived.v1': ({ body }) => archiveText(body),
  'card.restored.v1': restoreText,
  'card.copied.v1': ({ body }) => copiedText(body),
  'card.run-swapped.v1': ({ body }) => runSwappedText(body),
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
  return FACT_WRITERS[type]({ body, names });
}
