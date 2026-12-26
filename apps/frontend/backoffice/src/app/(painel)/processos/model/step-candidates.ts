import type { TaskCandidate } from '@/shared/api/task-candidates-contract';
import type { NamedCandidateKind } from '@/shared/process/task-candidates-text';

import type { StepCandidate } from './blocks';
import { STARTED_BY } from './expression-roots';

const CARD_ASSIGNEE: StepCandidate = { kind: 'card-assignee' };

/**
 * O candidato que a execução procura no diretório do espaço quando a tarefa abre: o que sai de uma expressão ou o que é
 * recortado pela unidade de uma pessoa.
 */
export interface CandidateRule extends StepCandidate {
  readonly kind: NamedCandidateKind;
}

/** A regra com o lugar dela na lista gravada, a partir de 1: é por ele que os problemas do serviço a citam. */
export interface PlacedRule {
  readonly position: number;
  readonly rule: CandidateRule;
}

/** Os candidatos do bloco, separados pelo que cada parte da tela edita. */
export interface CandidateParts {
  /** O que as listas do espaço marcam. */
  readonly listed: readonly TaskCandidate[];
  readonly cardAssignee: boolean;
  readonly rules: readonly CandidateRule[];
}

/** O primeiro uso de uma regra: o gestor da unidade de quem iniciou, com o cargo por escolher. */
export const NEW_RULE: CandidateRule = {
  kind: 'position',
  sameUnitAs: STARTED_BY,
};

function ruleOf(candidate: StepCandidate): CandidateRule | null {
  const { kind, expression, sameUnitAs } = candidate;
  if (kind === 'card-assignee') {
    return null;
  }
  return expression === undefined && sameUnitAs === undefined
    ? null
    : { ...candidate, kind };
}

export function placedRules(
  candidates: readonly StepCandidate[],
): readonly PlacedRule[] {
  return candidates.flatMap((candidate, index) => {
    const rule = ruleOf(candidate);
    return rule === null ? [] : [{ position: index + 1, rule }];
  });
}

export function candidateParts(
  candidates: readonly StepCandidate[],
): CandidateParts {
  const listed: TaskCandidate[] = [];
  for (const candidate of candidates) {
    const { kind, id } = candidate;
    if (
      kind !== 'card-assignee' &&
      id !== undefined &&
      ruleOf(candidate) === null
    ) {
      listed.push({ kind, id });
    }
  }
  return {
    listed,
    cardAssignee: candidates.some(({ kind }) => kind === 'card-assignee'),
    rules: placedRules(candidates).map(({ rule }) => rule),
  };
}

/** A lista que o documento grava: o que foi marcado nas listas, o responsável do cartão e, no fim, as regras. */
export function drawnCandidates({
  listed,
  cardAssignee,
  rules,
}: CandidateParts): readonly StepCandidate[] {
  const drawn: StepCandidate[] = [];
  for (const { kind, id } of listed) {
    if (kind !== 'anyone' && id !== null) {
      drawn.push({ kind, id });
    }
  }
  return [...drawn, ...(cardAssignee ? [CARD_ASSIGNEE] : []), ...rules];
}

/** Como a regra diz quem é: a escolha na lista do espaço ou uma expressão. */
export type RuleSource = 'listed' | 'expression';

export function ruleSource({ expression }: CandidateRule): RuleSource {
  return expression === undefined ? 'listed' : 'expression';
}

/**
 * A regra com a outra forma de dizer quem é, sem o que a anterior dizia.
 *
 * WHY: a escolha na lista sem recorte é um candidato das listas, e não uma regra; quem troca para ela começa pelo
 * recorte de quem iniciou.
 */
export function withSource(
  rule: CandidateRule,
  source: RuleSource,
): CandidateRule {
  const { kind, sameUnitAs } = rule;
  return source === 'expression'
    ? {
        kind,
        expression: '',
        ...(sameUnitAs === undefined ? {} : { sameUnitAs }),
      }
    : { kind, sameUnitAs: sameUnitAs ?? STARTED_BY };
}

/** A regra de outro tipo: o id escolhido era do tipo anterior e sai; a expressão fica. */
export function withKind(
  rule: CandidateRule,
  kind: NamedCandidateKind,
): CandidateRule {
  const { id: _previous, ...kept } = rule;
  return { ...kept, kind };
}

/** De qual unidade a pessoa precisa ser: a de quem iniciou, a de outra pessoa, dita por expressão, ou qualquer uma. */
export type RuleUnit = 'starter' | 'person' | 'any';

export function ruleUnit({ sameUnitAs }: CandidateRule): RuleUnit {
  if (sameUnitAs === undefined) {
    return 'any';
  }
  return sameUnitAs.trim() === STARTED_BY ? 'starter' : 'person';
}

export function withUnit(rule: CandidateRule, unit: RuleUnit): CandidateRule {
  const { sameUnitAs: _previous, ...kept } = rule;
  if (unit === 'any') {
    return kept;
  }
  return { ...kept, sameUnitAs: unit === 'starter' ? STARTED_BY : '' };
}
