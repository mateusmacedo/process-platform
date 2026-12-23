import conformance from '@org/contracts/conformance/form-visibility-cases.json';

import { celFormRules } from './cel-form-rules';
import { validateValues } from './field-validation';
import type { DataValue, FieldValues, StepField } from './fields';
import { hasFormRules, visibleFields } from './form-visibility';

interface ConformanceCase {
  readonly name: string;
  readonly fields: readonly StepField[];
  readonly values: FieldValues;
  readonly result: {
    readonly visible: readonly string[];
    readonly values: Readonly<Record<string, DataValue>>;
    readonly missing: readonly string[];
    readonly invalid: readonly string[];
  };
}

const cases = conformance.cases as unknown as readonly ConformanceCase[];

function outcomeOf({ fields, values }: ConformanceCase) {
  const visible = visibleFields({ fields, values, rules: celFormRules });
  const check = validateValues({ fields: visible, values });
  const data: Record<string, DataValue> = {};
  for (const field of visible) {
    const one = validateValues({ fields: [field], values });
    Object.assign(data, one.ok ? one.data : {});
  }
  return {
    visible: visible.map((field) => field.id),
    values: data,
    missing: check.ok ? [] : check.missing,
    invalid: check.ok ? [] : check.invalid,
  };
}

describe('regra de exibição: casos de conformidade com o backend', () => {
  it('roda todos os casos comuns', () => {
    expect(cases).toHaveLength(51);
  });

  it.each(cases)('$name', (testCase) => {
    expect(outcomeOf(testCase)).toEqual(testCase.result);
  });
});

describe('hasFormRules', () => {
  const field: StepField = {
    id: 'a',
    label: 'A',
    type: 'text',
    required: false,
  };

  it('não conta a regra ausente nem a em branco', () => {
    expect(hasFormRules([field, { ...field, visibleWhen: ' ' }])).toBe(false);
  });

  it('acha a regra escrita', () => {
    expect(hasFormRules([field, { ...field, visibleWhen: 'true' }])).toBe(true);
  });
});
