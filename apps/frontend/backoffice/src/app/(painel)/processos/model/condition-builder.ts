import type { OfferedType } from './data-catalog';
import { STEPS_ROOT } from './expression-roots';
import type { Option } from './fields';

export type ConditionOperator = '==' | '!=' | '>' | '>=' | '<' | '<=';

/** Valor comparado numa condição simples: texto, número ou verdadeiro/falso. */
export type ConditionValue = string | number | boolean;

/** Condição que o construtor monta: um dado de um bloco, uma comparação e um valor. */
export interface SimpleCondition {
  readonly stepKey: string;
  readonly dataKey: string;
  readonly operator: ConditionOperator;
  readonly value: ConditionValue;
}

const EQUALITY: readonly Option<ConditionOperator>[] = [
  { value: '==', label: 'é igual a' },
  { value: '!=', label: 'é diferente de' },
];

const ORDER: readonly Option<ConditionOperator>[] = [
  { value: '>', label: 'é maior que' },
  { value: '>=', label: 'é maior ou igual a' },
  { value: '<', label: 'é menor que' },
  { value: '<=', label: 'é menor ou igual a' },
];

/** Tipos de dado com ordem: número, data e o que uma expressão calcula. */
const ORDERED_TYPES: ReadonlySet<OfferedType> = new Set([
  'number',
  'date',
  'computed',
]);

/** Comparações que fazem sentido para o tipo do dado, na ordem da lista. */
export function operatorsFor(
  type: OfferedType,
): readonly Option<ConditionOperator>[] {
  if (type === 'checkbox') {
    return EQUALITY.slice(0, 1);
  }
  return ORDERED_TYPES.has(type) ? [...EQUALITY, ...ORDER] : EQUALITY;
}

/** O valor como a linguagem de expressão o escreve. */
export function writeLiteral(value: ConditionValue): string {
  return typeof value === 'string' ? JSON.stringify(value) : String(value);
}

/** O símbolo como comparação; `undefined` para o que não é uma. */
export function toOperator(symbol: string): ConditionOperator | undefined {
  return OPERATORS.find((candidate) => candidate === symbol);
}

/**
 * A condição escrita na linguagem de expressão: `etapas.pedido.valor > 1000`.
 *
 * NOTE: o texto vai entre aspas duplas com os escapes do JSON, que a linguagem de expressão lê do mesmo jeito.
 */
export function writeCondition(condition: SimpleCondition): string {
  const { stepKey, dataKey, operator, value } = condition;
  return `${STEPS_ROOT}.${stepKey}.${dataKey} ${operator} ${writeLiteral(value)}`;
}

const SIMPLE = new RegExp(
  String.raw`^${STEPS_ROOT}\.([a-z][a-z0-9_]*)\.([a-z][a-z0-9_]*)\s*(==|!=|>=|<=|>|<)\s*(.+)$`,
);

const NUMBER = /^-?\d+(\.\d+)?$/;

const OPERATORS: readonly ConditionOperator[] = [
  '==',
  '!=',
  '>',
  '>=',
  '<',
  '<=',
];

// WHY: texto que não fecha as aspas ou tem escape inválido não é condição simples; fica para o modo de texto.
export function readLiteral(text: string): ConditionValue | undefined {
  if (text === 'true') {
    return true;
  }
  if (text === 'false') {
    return false;
  }
  if (NUMBER.test(text)) {
    return Number(text);
  }
  if (!text.startsWith('"')) {
    return undefined;
  }
  try {
    const parsed: unknown = JSON.parse(text);
    return typeof parsed === 'string' ? parsed : undefined;
  } catch {
    return undefined;
  }
}

/**
 * Lê uma condição no formato que o construtor monta; `undefined` para qualquer outra expressão, que então só é
 * editada como texto.
 */
export function readCondition(expression: string): SimpleCondition | undefined {
  const match = SIMPLE.exec(expression.trim());
  if (match === null) {
    return undefined;
  }
  const [, stepKey = '', dataKey = '', operator = '', literal = ''] = match;
  const value = readLiteral(literal.trim());
  const known = toOperator(operator);
  if (value === undefined || known === undefined) {
    return undefined;
  }
  return { stepKey, dataKey, operator: known, value };
}

export interface TypedValueParams {
  readonly type: OfferedType;
  /** O que a pessoa digitou ou escolheu. */
  readonly text: string;
}

/** O valor digitado no tipo do dado; `undefined` enquanto ele não serve (vazio ou número incompleto). */
export function typedValue(
  params: TypedValueParams,
): ConditionValue | undefined {
  const { type, text } = params;
  if (type === 'checkbox') {
    return text === 'true';
  }
  const trimmed = text.trim();
  if (trimmed === '') {
    return undefined;
  }
  if (type === 'number') {
    const amount = Number(trimmed);
    return Number.isFinite(amount) ? amount : undefined;
  }
  return trimmed;
}
