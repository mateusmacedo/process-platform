import {
  type ExpressionEngine,
  type ExpressionScope,
  evaluateValue,
} from './expression';
import type { FieldValues, StepField } from './fields';
import type { DataValue } from './run-data';

const DATE_ONLY = /^\d{4}-\d{2}-\d{2}$/;

interface FormValueParams {
  readonly field: StepField;
  readonly value: DataValue;
}

/**
 * O valor calculado, na forma que o campo da tela espera: a marca da caixa ou o texto digitável. `undefined` quando
 * o valor não serve ao tipo do campo, que então começa vazio.
 */
function formValue(params: FormValueParams): string | boolean | undefined {
  const { field, value } = params;
  if (field.type === 'checkbox') {
    return typeof value === 'boolean' ? value : undefined;
  }
  if (typeof value === 'boolean') {
    return undefined;
  }
  const text = String(value).trim();
  if (text === '') {
    return undefined;
  }
  if (field.type === 'number') {
    return Number.isFinite(Number(text)) ? text : undefined;
  }
  if (field.type === 'date') {
    return DATE_ONLY.test(text) ? text : undefined;
  }
  if (field.type === 'choice') {
    const options = field.options ?? [];
    return options.includes(text) ? text : undefined;
  }
  return text;
}

export interface InitialValuesParams {
  readonly expressions: ExpressionEngine;
  readonly fields?: readonly StepField[];
  /** Dados que as expressões enxergam no nível da etapa. */
  readonly scope: ExpressionScope;
}

/**
 * Valores com que os campos da etapa começam, pelo id do campo, calculados pela expressão de cada um. O campo sem
 * expressão, o que não pôde ser calculado e o valor que não serve ao tipo ficam de fora: a pessoa preenche.
 */
export function initialValues(params: InitialValuesParams): FieldValues {
  const { expressions, fields = [], scope } = params;
  const values: Record<string, string | boolean> = {};
  for (const field of fields) {
    const { initial } = field;
    if (initial === undefined) {
      continue;
    }
    const result = evaluateValue({ expressions, expression: initial, scope });
    if (!result.ok) {
      continue;
    }
    const value = formValue({ field, value: result.value });
    if (value !== undefined) {
      values[field.id] = value;
    }
  }
  return values;
}
