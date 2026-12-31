import conformance from '@org/contracts/conformance/condition-writing-cases.json';

import type { FieldType } from '@/shared/process/fields';
import { literalFor } from '../description/model/materialize-values';
import {
  type ConditionOperator,
  readCondition,
  readPresence,
  swapOperator,
  writeCondition,
  writePresence,
} from './condition-builder';
import { readFieldRule, writeRootedRule } from './field-visibility-rule';

interface WritingCase {
  readonly name: string;
  readonly target: 'branch' | 'field' | 'subfield';
  readonly stepKey?: string;
  readonly dataKey: string;
  readonly fieldType: FieldType;
  readonly operator: string;
  readonly value: string;
  readonly expression: string;
}

interface ReadingCase {
  readonly name: string;
  readonly target: 'branch' | 'field';
  readonly expression: string;
  readonly result: Readonly<Record<string, unknown>> | null;
}

interface SwapCase {
  readonly name: string;
  readonly expression: string;
  readonly operator: ConditionOperator;
  readonly expected: string;
}

const ROOTS = { field: 'formulario', subfield: 'linha' } as const;

function write(given: WritingCase): string {
  const { target, stepKey = '', dataKey, operator, value } = given;
  const filled = operator === 'filled';
  const presence = filled || operator === 'empty';
  const comparison = operator as ConditionOperator;
  const literal = literalFor({ type: given.fieldType, value });
  if (target === 'branch') {
    return presence
      ? writePresence({ reference: `etapas.${stepKey}.${dataKey}`, filled })
      : writeCondition({
          stepKey,
          dataKey,
          operator: comparison,
          value: literal,
        });
  }
  return writeRootedRule({
    root: ROOTS[target],
    rule: presence
      ? { kind: 'presence', name: dataKey, filled }
      : {
          kind: 'compare',
          name: dataKey,
          operator: comparison,
          value: literal,
        },
  });
}

function splitPath(path: string) {
  const [stepKey = '', ...rest] = path.split('.');
  return { stepKey, dataKey: rest.join('.') };
}

function readBranch(expression: string) {
  const condition = readCondition(expression);
  if (condition !== undefined) {
    return { kind: 'compare', ...condition };
  }
  const presence = readPresence({ expression, root: 'etapas' });
  return presence === undefined
    ? null
    : {
        kind: 'presence',
        ...splitPath(presence.path),
        filled: presence.filled,
      };
}

function readField(expression: string) {
  const rule = readFieldRule(expression);
  if (rule === undefined) {
    return null;
  }
  const { name, ...rest } = rule;
  return { ...rest, dataKey: name };
}

describe('written condition conformance', () => {
  it.each(conformance.writing as unknown as readonly WritingCase[])(
    'writes $name',
    (given) => {
      expect(write(given)).toBe(given.expression);
    },
  );

  it.each(conformance.reading as unknown as readonly ReadingCase[])(
    'reads $name',
    ({ target, expression, result }) => {
      const read = target === 'branch' ? readBranch : readField;

      expect(read(expression)).toEqual(result);
    },
  );

  it.each(conformance.operatorSwaps as unknown as readonly SwapCase[])(
    'swaps only the symbol: $name',
    ({ expression, operator, expected }) => {
      expect(swapOperator({ expression, operator })).toBe(expected);
    },
  );

  it.each([
    'etapas.pedido.valor > 1000 && etapas.pedido.urgente == true',
    'has(etapas.pedido.itens)',
  ])('does not swap the operator of %s', (expression) => {
    expect(swapOperator({ expression, operator: '>=' })).toBeUndefined();
  });
});
