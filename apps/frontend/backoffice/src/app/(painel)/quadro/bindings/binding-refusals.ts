import type { BindingActivation } from '@/shared/api/binding-api';
import type { ProblemField } from '@/shared/api/problem';

/** Os motivos do `422 binding_invalid`, cada um no campo da tela a que se refere. */
export interface BindingRefusals {
  readonly trigger?: string;
  readonly cardType?: string;
  /** O Início por onde o processo começa. */
  readonly start?: string;
  readonly processVersion?: string;
  /** O que o marco faz com a coluna cheia. */
  readonly atCapacity?: string;
  /** Pelo nome do marco. */
  readonly milestones: Readonly<Record<string, string>>;
  /** Pelo id da coluna protegida. */
  readonly guarded: Readonly<Record<string, string>>;
  /** O que não tem campo na tela, como a chave do vínculo. */
  readonly other: readonly string[];
}

export const NO_REFUSALS: BindingRefusals = {
  milestones: {},
  guarded: {},
  other: [],
};

const MILESTONE_FIELD = /^milestones\[(\d+)\]\.(?:milestone|columnId)$/;
const GUARDED_FIELD = /^guardedColumnIds\[(\d+)\]$/;

/** Qual campo da tela recebe o motivo de cada nome de campo do corpo. */
const SIMPLE_FIELDS: Readonly<
  Record<
    string,
    'trigger' | 'cardType' | 'start' | 'processVersion' | 'atCapacity'
  >
> = {
  triggerColumnId: 'trigger',
  cardTypeMatch: 'cardType',
  cardTypeId: 'cardType',
  startNodeId: 'start',
  processId: 'processVersion',
  processVersion: 'processVersion',
  onAutomatedMoveAtCapacity: 'atCapacity',
};

interface Collected {
  trigger?: string;
  cardType?: string;
  start?: string;
  processVersion?: string;
  atCapacity?: string;
  readonly milestones: Record<string, string>;
  readonly guarded: Record<string, string>;
  readonly other: string[];
}

interface PlaceParams {
  readonly field: ProblemField;
  readonly activation: BindingActivation;
  readonly collected: Collected;
}

/** Põe o motivo no item da lista que o índice do campo aponta; sem o item, ele fica entre os demais. */
function placeListed({ field, activation, collected }: PlaceParams): boolean {
  const milestone = MILESTONE_FIELD.exec(field.name);
  if (milestone) {
    const target = activation.milestones[Number(milestone[1])];
    if (target) {
      collected.milestones[target.milestone] = field.message;
      return true;
    }
  }
  const guarded = GUARDED_FIELD.exec(field.name);
  if (guarded) {
    const columnId = activation.guardedColumnIds[Number(guarded[1])];
    if (columnId) {
      collected.guarded[columnId] = field.message;
      return true;
    }
  }
  return false;
}

export interface RefusalsParams {
  /** Os campos recusados, como o `board` os devolveu. */
  readonly fields: readonly ProblemField[];
  /** A ativação enviada, que dá o marco e a coluna de cada índice. */
  readonly activation: BindingActivation;
}

/**
 * Lê os campos do `422 binding_invalid` (`triggerColumnId`, `startNodeId`, `cardTypeId`, `processVersion`,
 * `milestones[i].milestone`, `milestones[i].columnId`, `onAutomatedMoveAtCapacity`, `guardedColumnIds[i]`, `bindingKey`) e põe cada motivo no
 * campo da tela.
 */
export function refusalsOf(params: RefusalsParams): BindingRefusals {
  const { fields, activation } = params;
  const collected: Collected = { milestones: {}, guarded: {}, other: [] };
  for (const field of fields) {
    const simple = Object.hasOwn(SIMPLE_FIELDS, field.name)
      ? SIMPLE_FIELDS[field.name]
      : undefined;
    if (simple !== undefined) {
      collected[simple] = field.message;
      continue;
    }
    if (!placeListed({ field, activation, collected })) {
      collected.other.push(field.message);
    }
  }
  return collected;
}
