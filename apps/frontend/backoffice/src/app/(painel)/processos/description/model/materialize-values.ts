import type { FieldType } from '@/shared/process/fields';
import type { ConditionValue } from '../../model/condition-builder';

/** `filled` e `empty` perguntam se há resposta; os demais operadores comparam com um valor. */
export function presenceOf(operator: string): boolean | undefined {
  if (operator === 'filled') {
    return true;
  }
  return operator === 'empty' ? false : undefined;
}

interface Literal {
  readonly type: FieldType | undefined;
  readonly value: string;
}

/** O valor escrito pela proposta no tipo do campo que ele compara. */
export function literalFor({ type, value }: Literal): ConditionValue {
  if (type === 'checkbox') {
    return value === 'true';
  }
  const number = Number(value);
  const numeric = value.trim() !== '' && Number.isFinite(number);
  return type === 'number' && numeric ? number : value;
}
