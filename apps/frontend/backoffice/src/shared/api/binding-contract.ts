import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  knownOption,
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

/** Se uma pessoa pode mudar o cartão de coluna enquanto o processo dele corre. */
export type ManualColumnChanges = 'allowed' | 'blocked';

export const MANUAL_COLUMN_CHANGES: readonly ManualColumnChanges[] = [
  'allowed',
  'blocked',
];

/**
 * O que o marco faz com a coluna de destino cheia pelo limite rígido: esperar a vaga (`wait`) ou passar do limite
 * (`exceed`).
 */
export type AutomatedMoveAtCapacity = 'wait' | 'exceed';

export const AUTOMATED_MOVES_AT_CAPACITY: readonly AutomatedMoveAtCapacity[] = [
  'wait',
  'exceed',
];

/** WHY: o vínculo gravado antes da opção existir não a traz, e o `board` o lê como `exceed`, o comportamento de antes. */
const UNSET_MOVE_AT_CAPACITY: AutomatedMoveAtCapacity = 'exceed';

/** O gatilho do vínculo: o cartão que uma pessoa põe na coluna, com o filtro de tipo. */
export interface BindingTrigger {
  readonly columnId: string;
  readonly cardTypeMatch: CardTypeMatch;
  /** O tipo do catálogo; `null` quando o filtro não é `catalog`. */
  readonly cardTypeId: string | null;
}

/** A coluna para onde o processo leva o cartão quando chega ao marco. */
export interface MilestoneColumn {
  readonly milestone: string;
  readonly columnId: string;
}

/** O vínculo entre o quadro e uma versão publicada de um processo, na versão em uso. */
export interface BindingData {
  readonly bindingKey: string;
  /** Versão do vínculo, que vai no `If-Match` da próxima ativação. */
  readonly version: number;
  readonly trigger: BindingTrigger;
  readonly processId: string;
  readonly processVersion: number;
  readonly milestones: readonly MilestoneColumn[];
  readonly guardedColumnIds: readonly string[];
  readonly manualColumnChangesDuringRun: ManualColumnChanges;
  readonly onAutomatedMoveAtCapacity: AutomatedMoveAtCapacity;
  readonly activatedBy: string;
  /** Quando a versão em uso foi ativada (ISO 8601). */
  readonly activatedAt: string;
}

function toTrigger(value: unknown): BindingTrigger | null {
  if (!isRecord(value) || !isFilledText(value.columnId)) {
    return null;
  }
  const cardTypeMatch = knownOption({
    value: value.cardTypeMatch,
    options: CARD_TYPE_MATCHES,
  });
  if (cardTypeMatch === undefined) {
    return null;
  }
  const cardTypeId = isFilledText(value.cardTypeId) ? value.cardTypeId : null;
  return { columnId: value.columnId, cardTypeMatch, cardTypeId };
}

function toMilestone(value: unknown): MilestoneColumn | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.milestone) ||
    !isFilledText(value.columnId)
  ) {
    return null;
  }
  return { milestone: value.milestone, columnId: value.columnId };
}

function toColumnId(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

interface BindingLists {
  readonly milestones: readonly MilestoneColumn[];
  readonly guardedColumnIds: readonly string[];
}

function listsOf(value: UnknownRecord): BindingLists | null {
  const milestones = listOf(value.milestones ?? [], toMilestone);
  const guardedColumnIds = listOf(value.guardedColumnIds ?? [], toColumnId);
  if (milestones === null || guardedColumnIds === null) {
    return null;
  }
  return { milestones, guardedColumnIds };
}

interface BindingIdentity {
  readonly bindingKey: string;
  readonly version: number;
  readonly processId: string;
  readonly processVersion: number;
}

function identityOf(value: UnknownRecord): BindingIdentity | null {
  const { bindingKey, version, processId, processVersion } = value;
  if (
    !isFilledText(bindingKey) ||
    !isPositiveInteger(version) ||
    !isFilledText(processId) ||
    !isPositiveInteger(processVersion)
  ) {
    return null;
  }
  return { bindingKey, version, processId, processVersion };
}

/** A opção da coluna cheia; ausente vale `exceed`, e um valor que o painel não conhece deixa o vínculo de fora. */
function moveAtCapacityOf(value: unknown): AutomatedMoveAtCapacity | undefined {
  if (value === undefined || value === null) {
    return UNSET_MOVE_AT_CAPACITY;
  }
  return knownOption({ value, options: AUTOMATED_MOVES_AT_CAPACITY });
}

/** Lê um vínculo do contrato do `board`; `null` quando ele sai do formato. */
export function toBinding(value: unknown): BindingData | null {
  if (!isRecord(value)) {
    return null;
  }
  const identity = identityOf(value);
  const trigger = toTrigger(value.trigger);
  const lists = listsOf(value);
  const manual = knownOption({
    value: value.manualColumnChangesDuringRun,
    options: MANUAL_COLUMN_CHANGES,
  });
  const atCapacity = moveAtCapacityOf(value.onAutomatedMoveAtCapacity);
  if (
    identity === null ||
    trigger === null ||
    lists === null ||
    manual === undefined ||
    atCapacity === undefined
  ) {
    return null;
  }
  return {
    ...identity,
    trigger,
    ...lists,
    manualColumnChangesDuringRun: manual,
    onAutomatedMoveAtCapacity: atCapacity,
    activatedBy: isFilledText(value.activatedBy) ? value.activatedBy : '',
    activatedAt: isFilledText(value.activatedAt) ? value.activatedAt : '',
  };
}

/** Lê a lista de vínculos do quadro; `null` quando algum item sai do formato. */
export function toBindings(value: unknown): readonly BindingData[] | null {
  if (!isRecord(value)) {
    return null;
  }
  return listOf(value.items ?? [], toBinding);
}
