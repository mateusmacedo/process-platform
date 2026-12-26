/** O gatilho de um vínculo do quadro e o que houve com os eventos que ele recebeu, no contrato do `board`. */
import {
  isStartEventKind,
  type StartEventFacts,
} from '@/shared/process/start-text';
import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  knownOption,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';

/** Que cartões o gatilho aceita: qualquer um, só os sem tipo do catálogo ou só os de um tipo do catálogo. */
export type CardTypeMatch = 'any' | 'default' | 'catalog';

export const CARD_TYPE_MATCHES: readonly CardTypeMatch[] = [
  'any',
  'default',
  'catalog',
];

/** O que começa o processo: o cartão que uma pessoa põe na coluna ou um evento, que cria o cartão nela. */
export type BindingTriggerKind = 'column' | 'event';

export const BINDING_TRIGGER_KINDS: readonly BindingTriggerKind[] = [
  'column',
  'event',
];

/** WHY: o vínculo ativado antes de existir o gatilho por evento não diz o tipo, e só a coluna o começava. */
const UNSET_TRIGGER_KIND: BindingTriggerKind = 'column';

/** Um Início por evento da versão vinculada. */
export interface BoundStart extends StartEventFacts {
  readonly nodeId: string;
  readonly name: string;
}

export interface BindingTrigger {
  readonly kind: BindingTriggerKind;
  /** A coluna em que a pessoa põe o cartão ou, no vínculo por evento, em que ele nasce. */
  readonly columnId: string;
  readonly cardTypeMatch: CardTypeMatch;
  /** O tipo do catálogo; `null` quando o filtro não é `catalog`. */
  readonly cardTypeId: string | null;
  /** O Início escolhido, quando a versão tem mais de um sem gatilho. */
  readonly startNodeId?: string;
  /** Só no vínculo por evento. */
  readonly starts?: readonly BoundStart[];
}

/** Os eventos que o quadro recusou por um motivo. */
export interface RefusedOccurrences {
  readonly code: string;
  readonly count: number;
  /** A última recusa (ISO 8601). */
  readonly lastAt: string;
}

/** Os eventos que ainda não viraram cartão. */
export interface BindingOccurrences {
  readonly waiting: number;
  readonly refused: readonly RefusedOccurrences[];
}

function toBoundStart(value: unknown): BoundStart | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.nodeId) ||
    !isStartEventKind(value.kind)
  ) {
    return null;
  }
  const { nodeId, kind } = value;
  const eventName = optionalText(value.eventName);
  return {
    nodeId,
    name: optionalText(value.name) ?? nodeId,
    kind,
    ...(eventName !== undefined && { eventName }),
  };
}

function toBoundStarts(value: unknown): readonly BoundStart[] {
  const items: readonly unknown[] = Array.isArray(value) ? value : [];
  return items.map(toBoundStart).filter((start) => start !== null);
}

function kindOf(value: unknown): BindingTriggerKind | undefined {
  return value === undefined || value === null
    ? UNSET_TRIGGER_KIND
    : knownOption({ value, options: BINDING_TRIGGER_KINDS });
}

function eventPart(value: UnknownRecord): Pick<BindingTrigger, 'starts'> {
  return { starts: toBoundStarts(value.starts) };
}

function columnPart(value: UnknownRecord): Pick<BindingTrigger, 'startNodeId'> {
  const startNodeId = optionalText(value.startNodeId);
  return startNodeId === undefined ? {} : { startNodeId };
}

/** Lê o gatilho; `null` quando ele sai do formato. */
export function toTrigger(value: unknown): BindingTrigger | null {
  if (!isRecord(value) || !isFilledText(value.columnId)) {
    return null;
  }
  const kind = kindOf(value.kind);
  const cardTypeMatch = knownOption({
    value: value.cardTypeMatch,
    options: CARD_TYPE_MATCHES,
  });
  if (kind === undefined || cardTypeMatch === undefined) {
    return null;
  }
  return {
    kind,
    columnId: value.columnId,
    cardTypeMatch,
    cardTypeId: isFilledText(value.cardTypeId) ? value.cardTypeId : null,
    ...(kind === 'event' ? eventPart(value) : columnPart(value)),
  };
}

function toRefused(value: unknown): RefusedOccurrences | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.code) ||
    !isPositiveInteger(value.count)
  ) {
    return null;
  }
  return {
    code: value.code,
    count: value.count,
    lastAt: optionalText(value.lastAt) ?? '',
  };
}

/** Os eventos que não viraram cartão; ausente quando todos viraram. */
export function toOccurrences(value: unknown): BindingOccurrences | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  const waiting = isPositiveInteger(value.waiting) ? value.waiting : 0;
  const refused = listOf(value.refused ?? [], toRefused) ?? [];
  return waiting === 0 && refused.length === 0
    ? undefined
    : { waiting, refused };
}
