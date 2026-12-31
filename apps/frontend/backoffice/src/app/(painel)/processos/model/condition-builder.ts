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

/** A pergunta a um dado que não se compara com um valor só: se há resposta. */
export type PresenceComparison = 'filled' | 'empty';

export const GROUP_COMPARISONS: readonly Option<PresenceComparison>[] = [
  { value: 'filled', label: 'tem alguma linha' },
  { value: 'empty', label: 'não tem nenhuma linha' },
];

export function isPresence(
  comparison: string,
): comparison is PresenceComparison {
  return comparison === 'filled' || comparison === 'empty';
}

export interface ReadPresenceParams {
  readonly expression: string;
  /** A raiz do dado: a das etapas ou a do formulário. */
  readonly root: string;
}

export interface Presence {
  /** O caminho do dado depois da raiz. */
  readonly path: string;
  readonly filled: boolean;
}

/** Lê `has(<raiz>.<caminho>)` e a negação; `undefined` para outra expressão. */
export function readPresence({
  expression,
  root,
}: ReadPresenceParams): Presence | undefined {
  const path =
    root === STEPS_ROOT ? String.raw`${STEP_KEY}\.${DATA_PATH}` : DATA_PATH;
  const pattern = new RegExp(String.raw`^(!?)has\(${root}\.(${path})\)$`);
  const match = pattern.exec(expression.trim());
  if (match === null) {
    return undefined;
  }
  const [, negation = '', read = ''] = match;
  return { path: read, filled: negation === '' };
}

export interface WritePresenceParams {
  /** O dado com a raiz: `etapas.<bloco>.<dado>` ou `formulario.<chave>`. */
  readonly reference: string;
  readonly filled: boolean;
}

export function writePresence({
  reference,
  filled,
}: WritePresenceParams): string {
  return `${filled ? '' : '!'}has(${reference})`;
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

/** O nome do dado ou o caminho por dentro de um objeto da carga, em que os nomes aceitam maiúsculas. */
export const DATA_PATH = String.raw`[A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*`;

const STEP_KEY = '[a-z][a-z0-9_]*';

const SIMPLE = new RegExp(
  String.raw`^${STEPS_ROOT}\.(${STEP_KEY})\.(${DATA_PATH})\s*(==|!=|>=|<=|>|<)\s*(.+)$`,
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

export interface SwapOperatorParams {
  /** A condição de um ramo, como está gravada. */
  readonly expression: string;
  readonly operator: ConditionOperator;
}

/**
 * Troca só o símbolo da comparação no texto original, com o espaçamento e o valor como estavam; `undefined` para o que
 * o `readCondition` não lê.
 *
 * WHY: as chaves não têm símbolo de comparação, então a primeira ocorrência é o operador, e não o texto do valor.
 */
export function swapOperator({
  expression,
  operator,
}: SwapOperatorParams): string | undefined {
  const condition = readCondition(expression);
  if (condition === undefined) {
    return undefined;
  }
  return expression.replace(condition.operator, operator);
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
