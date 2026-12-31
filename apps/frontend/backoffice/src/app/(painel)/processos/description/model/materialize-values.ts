import type { ConditionValue } from '../../model/condition-builder';
import type { OfferedType } from '../../model/data-catalog';

/** `filled` e `empty` perguntam se há resposta; os demais operadores comparam com um valor. */
export function presenceOf(operator: string): boolean | undefined {
  if (operator === 'filled') {
    return true;
  }
  return operator === 'empty' ? false : undefined;
}

interface Literal {
  readonly type: OfferedType | undefined;
  readonly value: string;
}

/** WHY: o número com zero à esquerda é um código, e segue como texto. */
const CALCULATED_NUMBER = /^-?(?:0|[1-9]\d*)(?:\.\d+)?$/;

/**
 * O valor escrito pela proposta no tipo do dado que ele compara.
 *
 * WHY: a saída calculada de um subprocesso não declara o tipo, então ele vem do próprio valor: número e booleano vão
 * sem aspas, para o motor não comparar texto com número.
 */
export function literalFor({ type, value }: Literal): ConditionValue {
  const booleanText = value === 'true' || value === 'false';
  if (type === 'checkbox' || (type === 'computed' && booleanText)) {
    return value === 'true';
  }
  if (type === 'computed') {
    return CALCULATED_NUMBER.test(value) ? Number(value) : value;
  }
  const number = Number(value);
  const numeric = value.trim() !== '' && Number.isFinite(number);
  return type === 'number' && numeric ? number : value;
}
