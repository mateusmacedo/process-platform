import {
  REPETITION_MODES,
  type RepetitionMode,
} from '@/shared/process/step-instance';

/** De onde vêm as instâncias: os itens de uma lista, um número ou os candidatos da tarefa. */
export type RepetitionSourceKind = 'list' | 'count' | 'candidates';

export interface RepetitionSource {
  readonly kind: RepetitionSourceKind;
  /** A expressão que dá a lista ou o número; a repetição por candidato não tem. */
  readonly expression?: string;
}

/** Como uma etapa de pessoa se repete, do jeito que o documento grava (ADR 0041). */
export interface StepRepetition {
  readonly mode: RepetitionMode;
  /** Quantas instâncias ficam abertas ao mesmo tempo, de 1 a 100; sem ele, todas de uma vez. */
  readonly maxConcurrency?: number;
  readonly source: RepetitionSource;
  /** A expressão que, verdadeira, dispensa as instâncias que faltam; sem ela, a etapa espera todas. */
  readonly completionCondition?: string;
}

/** Uma mudança na repetição, com o que o desfazer junta num passo só. */
export interface RepetitionEdit {
  readonly repetition: StepRepetition;
  /** A chave da etapa, quando a condição passa a citá-la. */
  readonly key?: string;
  /** O que está sendo digitado; `null` numa escolha, que vira um passo próprio. */
  readonly typing: string | null;
}

const SOURCE_KINDS: ReadonlySet<unknown> = new Set<RepetitionSourceKind>([
  'list',
  'count',
  'candidates',
]);

export function isRepetitionSourceKind(
  value: unknown,
): value is RepetitionSourceKind {
  return SOURCE_KINDS.has(value);
}

const MODES: ReadonlySet<unknown> = new Set(REPETITION_MODES);

export function isRepetitionMode(value: unknown): value is RepetitionMode {
  return MODES.has(value);
}

/** O começo de quem liga a repetição: todas ao mesmo tempo, por item de uma lista ainda por escolher. */
export const NEW_REPETITION: StepRepetition = {
  mode: 'parallel',
  source: { kind: 'list' },
};

function filled(text: string): string | undefined {
  return text.trim() === '' ? undefined : text;
}

/** Trocar a origem tira a expressão: a que dava uma lista não dá um número. */
export function withSourceKind(
  repetition: StepRepetition,
  kind: RepetitionSourceKind,
): StepRepetition {
  return { ...repetition, source: { kind } };
}

export function withSourceExpression(
  repetition: StepRepetition,
  text: string,
): StepRepetition {
  const { kind } = repetition.source;
  const expression = filled(text);
  const source = expression === undefined ? { kind } : { kind, expression };
  return { ...repetition, source };
}

/** O teto só vale para as que abrem ao mesmo tempo, e sai com elas. */
export function withMode(
  repetition: StepRepetition,
  mode: RepetitionMode,
): StepRepetition {
  if (mode === 'parallel') {
    return { ...repetition, mode };
  }
  const { maxConcurrency: _previous, ...rest } = repetition;
  return { ...rest, mode };
}

export function withConcurrency(
  repetition: StepRepetition,
  maxConcurrency: number | undefined,
): StepRepetition {
  const { maxConcurrency: _previous, ...rest } = repetition;
  return maxConcurrency === undefined ? rest : { ...rest, maxConcurrency };
}

export function withCompletionCondition(
  repetition: StepRepetition,
  text: string,
): StepRepetition {
  const { completionCondition: _previous, ...rest } = repetition;
  const completionCondition = filled(text);
  return completionCondition === undefined
    ? rest
    : { ...rest, completionCondition };
}
