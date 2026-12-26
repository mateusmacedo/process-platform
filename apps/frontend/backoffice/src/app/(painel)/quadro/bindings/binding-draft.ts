import type { BindingActivation } from '@/shared/api/binding-api';
import type {
  AutomatedMoveAtCapacity,
  BindingData,
  ManualColumnChanges,
  MilestoneColumn,
} from '@/shared/api/binding-contract';
import type {
  BindingTriggerKind,
  CardTypeMatch,
} from '@/shared/api/binding-trigger-contract';
import type { OnBoard } from '@/shared/api/board-routes';
import type { ProcessStart } from '@/shared/process/process-starts';

import { chosenStart, triggerOf } from './binding-trigger-choice';
import {
  latestActiveVersion,
  type PublishedProcess,
} from './published-processes';

/** Valor de "qualquer tipo" no seletor de tipo de cartão. */
export const ANY_CARD_TYPE = '*';
/** Valor do tipo padrão, o cartão sem tipo do catálogo. */
export const DEFAULT_CARD_TYPE = '';

const KEY_LIMIT = 64;
const FALLBACK_KEY = 'vinculo';

/** O vínculo como a pessoa o edita na tela, antes de virar uma ativação. */
export interface BindingDraft {
  /** A chave do vínculo em uso; `undefined` num vínculo novo. */
  readonly bindingKey?: string;
  /** A versão em uso lida, que vai no `If-Match`; `0` num vínculo novo. */
  readonly revision: number;
  /** O que começa o processo; ausente enquanto a pessoa não escolhe, e vale o que a versão aceita. */
  readonly trigger?: BindingTriggerKind;
  /** O Início escolhido; vazio sem escolha. */
  readonly startNodeId: string;
  readonly triggerColumnId: string;
  /** `ANY_CARD_TYPE`, `DEFAULT_CARD_TYPE` ou o id de um tipo do catálogo. */
  readonly cardType: string;
  readonly processId: string;
  /** `0` enquanto nenhuma versão foi escolhida. */
  readonly processVersion: number;
  /** A coluna de destino de cada marco, pelo nome do marco; marco sem coluna não move o cartão. */
  readonly milestoneColumns: Readonly<Record<string, string>>;
  readonly guardedColumnIds: readonly string[];
  readonly manualChanges: ManualColumnChanges;
  /** O que o marco faz quando a coluna de destino está cheia pelo limite rígido. */
  readonly atCapacity: AutomatedMoveAtCapacity;
}

function cardTypeOf(binding: BindingData): string {
  const { cardTypeMatch, cardTypeId } = binding.trigger;
  if (cardTypeMatch === 'catalog' && cardTypeId !== null) {
    return cardTypeId;
  }
  return cardTypeMatch === 'default' ? DEFAULT_CARD_TYPE : ANY_CARD_TYPE;
}

/** O vínculo em uso, pronto para a pessoa alterar. */
export function draftOfBinding(binding: BindingData): BindingDraft {
  const milestoneColumns: Record<string, string> = {};
  for (const target of binding.milestones) {
    milestoneColumns[target.milestone] = target.columnId;
  }
  return {
    bindingKey: binding.bindingKey,
    revision: binding.version,
    trigger: binding.trigger.kind,
    startNodeId: binding.trigger.startNodeId ?? '',
    triggerColumnId: binding.trigger.columnId,
    cardType: cardTypeOf(binding),
    processId: binding.processId,
    processVersion: binding.processVersion,
    milestoneColumns,
    guardedColumnIds: binding.guardedColumnIds,
    manualChanges: binding.manualColumnChangesDuringRun,
    atCapacity: binding.onAutomatedMoveAtCapacity,
  };
}

export interface NewDraftParams {
  /** As colunas que podem iniciar o processo. */
  readonly startColumnIds: readonly string[];
  readonly processId: string;
  readonly processVersion: number;
}

/**
 * Um vínculo novo: a primeira coluna que pode iniciar, qualquer tipo de cartão, o processo dado e o marco que espera a
 * vaga na coluna cheia, como o ADR 0042 propõe.
 */
export function newBindingDraft(params: NewDraftParams): BindingDraft {
  return {
    revision: 0,
    startNodeId: '',
    triggerColumnId: params.startColumnIds[0] ?? '',
    cardType: ANY_CARD_TYPE,
    processId: params.processId,
    processVersion: params.processVersion,
    milestoneColumns: {},
    guardedColumnIds: [],
    manualChanges: 'allowed',
    atCapacity: 'wait',
  };
}

interface CardTypeFilter {
  readonly cardTypeMatch: CardTypeMatch;
  readonly cardTypeId?: string;
}

function cardTypeFilter(cardType: string): CardTypeFilter {
  if (cardType === ANY_CARD_TYPE) {
    return { cardTypeMatch: 'any' };
  }
  if (cardType === DEFAULT_CARD_TYPE) {
    return { cardTypeMatch: 'default' };
  }
  return { cardTypeMatch: 'catalog', cardTypeId: cardType };
}

export interface MilestoneTargetsParams {
  readonly draft: BindingDraft;
  /** Os marcos da versão escolhida, na ordem do desenho. */
  readonly milestones: readonly string[];
}

/** Os marcos da versão que têm coluna de destino, na ordem do desenho. */
export function milestoneTargets(
  params: MilestoneTargetsParams,
): MilestoneColumn[] {
  const { draft, milestones } = params;
  const targets: MilestoneColumn[] = [];
  for (const milestone of milestones) {
    const columnId = Object.hasOwn(draft.milestoneColumns, milestone)
      ? draft.milestoneColumns[milestone]
      : '';
    if (columnId) {
      targets.push({ milestone, columnId });
    }
  }
  return targets;
}

/** As colunas protegidas sem a de início, que é onde a pessoa põe o cartão. */
export function guardedWithoutTrigger(draft: BindingDraft): string[] {
  return draft.guardedColumnIds.filter(
    (columnId) => columnId !== draft.triggerColumnId,
  );
}

export interface ActivationParams {
  readonly on: OnBoard;
  readonly draft: BindingDraft;
  readonly bindingKey: string;
  readonly milestones: readonly string[];
  /** Os Inícios da versão escolhida. */
  readonly starts: readonly ProcessStart[];
  readonly idempotencyKey: string;
}

/** O que só o vínculo por coluna diz: o Início, quando há mais de um, e o tipo do cartão. */
function columnPart({
  draft,
  starts,
}: Pick<ActivationParams, 'draft' | 'starts'>): Partial<BindingActivation> {
  const startNodeId = chosenStart({ draft, starts })?.nodeId;
  return {
    ...(startNodeId !== undefined && { startNodeId }),
    ...cardTypeFilter(draft.cardType),
  };
}

/** A ativação que a tela envia para o rascunho, com só os marcos da versão e sem proteger a coluna de início. */
export function activationOf(params: ActivationParams): BindingActivation {
  const { on, draft, bindingKey, milestones, starts, idempotencyKey } = params;
  const trigger = triggerOf({ draft, starts });
  return {
    ...on,
    bindingKey,
    idempotencyKey,
    revision: draft.revision,
    trigger,
    triggerColumnId: draft.triggerColumnId,
    ...(trigger === 'column' && columnPart({ draft, starts })),
    processId: draft.processId,
    processVersion: draft.processVersion,
    milestones: milestoneTargets({ draft, milestones }),
    guardedColumnIds: guardedWithoutTrigger(draft),
    manualColumnChangesDuringRun: draft.manualChanges,
    onAutomatedMoveAtCapacity: draft.atCapacity,
  };
}

/**
 * O nome em minúsculas, sem acento, com o que não for letra ou número trocado por um hífen.
 *
 * WHY: a decomposição NFD separa a letra do acento, e o acento (marca combinante, de U+0300 a U+036F) sai antes da
 * troca por hífen.
 */
function slugOf(name: string): string {
  const plain = name
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase();
  let slug = '';
  for (const character of plain) {
    const kept = /[a-z0-9]/.test(character);
    if (kept) {
      slug += character;
    } else if (!slug.endsWith('-') && slug !== '') {
      slug += '-';
    }
  }
  return slug.replace(/-$/, '');
}

export interface BindingKeyParams {
  /** O nome do processo vinculado. */
  readonly name: string;
  /** As chaves que o quadro já usa. */
  readonly taken: readonly string[];
}

/**
 * A chave de um vínculo novo: o nome do processo no formato da chave (minúsculas sem acento, números e hífens entre
 * eles, até 64 caracteres), com `-2`, `-3`... quando o quadro já a usa.
 */
export function bindingKeyFor(params: BindingKeyParams): string {
  const { name, taken } = params;
  const base = slugOf(name) || FALLBACK_KEY;
  let candidate = base.slice(0, KEY_LIMIT).replace(/-$/, '');
  let counter = 1;
  while (taken.includes(candidate)) {
    counter += 1;
    const suffix = `-${counter}`;
    const room = KEY_LIMIT - suffix.length;
    candidate = `${base.slice(0, room).replace(/-$/, '')}${suffix}`;
  }
  return candidate;
}

export interface WithProcessParams {
  readonly draft: BindingDraft;
  readonly process: PublishedProcess;
}

/** O rascunho com outro processo, na versão ativa mais nova dele, sem os marcos nem o Início do anterior. */
export function withProcess(params: WithProcessParams): BindingDraft {
  const { draft, process } = params;
  return {
    ...draft,
    processId: process.id,
    processVersion: latestActiveVersion(process),
    startNodeId: '',
    milestoneColumns: {},
  };
}

export interface WithMilestoneParams {
  readonly draft: BindingDraft;
  readonly milestone: string;
  /** Vazia, o marco deixa de mover o cartão. */
  readonly columnId: string;
}

export function withMilestone(params: WithMilestoneParams): BindingDraft {
  const { draft, milestone, columnId } = params;
  return {
    ...draft,
    milestoneColumns: { ...draft.milestoneColumns, [milestone]: columnId },
  };
}

export interface WithGuardParams {
  readonly draft: BindingDraft;
  readonly columnId: string;
  readonly guarded: boolean;
}

export function withGuard(params: WithGuardParams): BindingDraft {
  const { draft, columnId, guarded } = params;
  const others = draft.guardedColumnIds.filter((id) => id !== columnId);
  return {
    ...draft,
    guardedColumnIds: guarded ? [...others, columnId] : others,
  };
}
