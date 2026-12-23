import { readAnswer } from './field-validation';
import {
  type DataValue,
  type FieldValues,
  fieldKey,
  type StepField,
} from './fields';
import { type FileReference, isFileReference } from './file-reference';

/** Uma resposta como a regra a lê: o arquivo é o nome dele. */
export type RuleAnswer = Exclude<DataValue, FileReference>;

export interface FormRuleParams {
  readonly rule: string;
  /** Respostas dos campos anteriores que aparecem, pela chave deles: é o `formulario` da regra. */
  readonly answers: Readonly<Record<string, RuleAnswer>>;
}

/** Porta do cálculo da regra: `true` só quando ela resulta em verdadeiro; erro e outro resultado dão `false`. */
export interface FormRuleEngine {
  matches(params: FormRuleParams): boolean;
}

export interface VisibleFieldsParams<F extends StepField> {
  readonly fields: readonly F[];
  readonly values: FieldValues;
  readonly rules: FormRuleEngine;
}

/** O campo tem regra de exibição; a regra em branco não conta. */
export function hasFormRule(field: StepField): boolean {
  return (field.visibleWhen?.trim() ?? '') !== '';
}

export function hasFormRules(fields: readonly StepField[]): boolean {
  return fields.some(hasFormRule);
}

// NOTE: a regra lê o arquivo pelo nome, como as expressões do backend (ADR 0053).
function asRuleAnswer(answer: DataValue): RuleAnswer {
  return isFileReference(answer) ? answer.name : answer;
}

/**
 * Os campos que aparecem, numa passada na ordem do formulário: cada regra lê só as respostas dos anteriores que
 * aparecem (ADR 0019).
 */
export function visibleFields<F extends StepField>(
  params: VisibleFieldsParams<F>,
): readonly F[] {
  const { fields, values, rules } = params;
  const answers: Record<string, RuleAnswer> = {};
  const visible: F[] = [];
  for (const field of fields) {
    const rule = field.visibleWhen ?? '';
    if (hasFormRule(field) && !rules.matches({ rule, answers })) {
      continue;
    }
    visible.push(field);
    const value = Object.hasOwn(values, field.id)
      ? values[field.id]
      : undefined;
    const answer = readAnswer({ field, value });
    if (answer !== undefined) {
      answers[fieldKey(field)] = asRuleAnswer(answer);
    }
  }
  return visible;
}
