import type { FieldType } from '@/shared/process/fields';

import {
  type ConditionOperator,
  type ConditionValue,
  GROUP_COMPARISONS,
  isPresence,
  operatorsFor,
  type PresenceComparison,
  readLiteral,
  readPresence,
  toOperator,
  typedValue,
  writeLiteral,
  writePresence,
} from './condition-builder';
import { FORM_ROOT } from './expression-roots';
import type { Option } from './fields';

export type ValuelessComparison = 'checked' | 'unchecked' | PresenceComparison;

export type RuleComparison = ConditionOperator | ValuelessComparison;

/** A regra que o menu monta: uma comparação com um valor, ou se há resposta. */
export type FieldRule =
  | {
      readonly kind: 'compare';
      readonly name: string;
      readonly operator: ConditionOperator;
      readonly value: ConditionValue;
    }
  | {
      readonly kind: 'presence';
      readonly name: string;
      readonly filled: boolean;
    };

const COMPARISON_TAIL = String.raw`\.([^=!<>]+)(==|!=|>=|<=|>|<)(.+)$`;

/** Lê a regra no formato que o menu monta; `undefined` para outra expressão. */
export function readFieldRule(expression: string): FieldRule | undefined {
  return readRootedRule({ expression, root: FORM_ROOT });
}

export interface RootedExpression {
  readonly expression: string;
  /** `formulario` no topo, `linha` no subcampo. */
  readonly root: string;
}

export function readRootedRule({
  expression,
  root,
}: RootedExpression): FieldRule | undefined {
  const text = expression.trim();
  const presence = readPresence({ expression: text, root });
  if (presence !== undefined) {
    return { kind: 'presence', name: presence.path, filled: presence.filled };
  }
  const match = new RegExp(`^${root}${COMPARISON_TAIL}`).exec(text);
  if (match === null) {
    return undefined;
  }
  const [, written = '', symbol = '', literal = ''] = match;
  const name = written.trim();
  const operator = toOperator(symbol);
  const value = readLiteral(literal.trim());
  if (operator === undefined || value === undefined) {
    return undefined;
  }
  return { kind: 'compare', name, operator, value };
}

export function writeFieldRule(rule: FieldRule): string {
  return writeRootedRule({ rule, root: FORM_ROOT });
}

export interface RootedRule {
  readonly rule: FieldRule;
  readonly root: string;
}

export function writeRootedRule({ rule, root }: RootedRule): string {
  const reference = `${root}.${rule.name}`;
  if (rule.kind === 'presence') {
    return writePresence({ reference, filled: rule.filled });
  }
  return `${reference} ${rule.operator} ${writeLiteral(rule.value)}`;
}

const CHECKBOX_COMPARISONS: readonly Option<RuleComparison>[] = [
  { value: 'checked', label: 'está marcada' },
  { value: 'unchecked', label: 'não está marcada' },
];

const LIST_COMPARISONS: readonly Option<RuleComparison>[] = [
  { value: 'filled', label: 'tem algum item' },
  { value: 'empty', label: 'não tem nenhum item' },
];

const LONG_TEXT_COMPARISONS: readonly Option<RuleComparison>[] = [
  { value: 'filled', label: 'foi preenchido' },
  { value: 'empty', label: 'não foi preenchido' },
];

/**
 * WHY: texto longo, arquivo, lista de valores e grupo não se comparam com um valor só, e a lista ou o grupo vazio conta como sem
 * resposta, então a pergunta que o menu faz a eles é se há resposta.
 */
export function comparisonsFor(
  type: FieldType,
): readonly Option<RuleComparison>[] {
  if (type === 'checkbox') {
    return CHECKBOX_COMPARISONS;
  }
  if (type === 'list') {
    return LIST_COMPARISONS;
  }
  if (type === 'group') {
    return GROUP_COMPARISONS;
  }
  return type === 'long-text' || type === 'file'
    ? LONG_TEXT_COMPARISONS
    : operatorsFor(type);
}

export function needsValue(
  comparison: RuleComparison,
): comparison is ConditionOperator {
  return toOperator(comparison) !== undefined;
}

export interface RuleForParams {
  readonly name: string;
  readonly type: FieldType;
  readonly comparison: RuleComparison;
  readonly text: string;
}

/** A regra da escolha feita no menu; `undefined` enquanto falta um valor que sirva. */
export function ruleFor(params: RuleForParams): FieldRule | undefined {
  const { name, type, comparison, text } = params;
  if (isPresence(comparison)) {
    return { kind: 'presence', name, filled: comparison === 'filled' };
  }
  if (comparison === 'checked' || comparison === 'unchecked') {
    const value = comparison === 'checked';
    return { kind: 'compare', name, operator: '==', value };
  }
  const value = typedValue({ type, text });
  return value === undefined
    ? undefined
    : { kind: 'compare', name, operator: comparison, value };
}

const VALUE_TYPES: Readonly<Partial<Record<FieldType, string>>> = {
  text: 'string',
  choice: 'string',
  date: 'string',
  number: 'number',
  checkbox: 'boolean',
};

export interface ComparisonOfParams {
  readonly rule: FieldRule;
  /** Tipo do campo citado. */
  readonly type: FieldType;
}

type CompareRule = Extract<FieldRule, { readonly kind: 'compare' }>;

export interface ValueSuitsParams {
  readonly rule: CompareRule;
  /** Tipo do campo citado. */
  readonly type: FieldType;
}

/** Se o valor da regra é do tipo que o campo citado responde; texto longo, lista e grupo não se comparam pelo menu. */
export function valueSuits({ rule, type }: ValueSuitsParams): boolean {
  const expected = VALUE_TYPES[type];
  return expected === undefined || typeof rule.value === expected;
}

function candidateOf(rule: FieldRule): RuleComparison | undefined {
  if (rule.kind === 'presence') {
    return rule.filled ? 'filled' : 'empty';
  }
  if (typeof rule.value !== 'boolean') {
    return rule.operator;
  }
  if (rule.operator !== '==') {
    return undefined;
  }
  return rule.value ? 'checked' : 'unchecked';
}

/** A comparação do menu que representa a regra; `undefined` quando ela não combina com o tipo do campo citado. */
export function comparisonOf({
  rule,
  type,
}: ComparisonOfParams): RuleComparison | undefined {
  if (rule.kind === 'compare' && typeof rule.value !== VALUE_TYPES[type]) {
    return undefined;
  }
  const candidate = candidateOf(rule);
  return comparisonsFor(type).find((option) => option.value === candidate)
    ?.value;
}
