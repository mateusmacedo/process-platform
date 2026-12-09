import conformance from '@org/contracts/conformance/expression-cases.json';

import { createCelExpressions } from './cel-expressions';
import type { DataPath, ExpressionScope } from './expression';

interface EvaluateResult {
  readonly ok: boolean;
  readonly value?: unknown;
  readonly message?: string;
}

interface EvaluateCase {
  readonly name: string;
  readonly expression: string;
  readonly result: EvaluateResult;
}

interface CheckResult {
  readonly ok: boolean;
  readonly references?: readonly DataPath[];
}

interface CheckCase {
  readonly name: string;
  readonly expression: string;
  readonly result: CheckResult;
}

interface ConformanceFile {
  readonly scope: ExpressionScope;
  readonly evaluate: readonly EvaluateCase[];
  readonly check: readonly CheckCase[];
}

const { scope, evaluate, check }: ConformanceFile = conformance;

function expectedEvaluation(result: EvaluateResult): object {
  if (result.ok) {
    return { ok: true, value: result.value };
  }
  if (result.message !== undefined) {
    return { ok: false, message: result.message };
  }
  return { ok: false };
}

function expectedCheck(result: CheckResult): object {
  if (result.ok) {
    return { ok: true, references: result.references };
  }
  return { ok: false };
}

/**
 * Os mesmos casos rodam contra o adaptador do serviço process, em Java
 * (`CelExpressionEngineConformanceTest`); o dialeto só está igual nos dois
 * quando todos passam nas duas linguagens.
 */
describe('createCelExpressions, casos de conformidade do dialeto', () => {
  const expressions = createCelExpressions();

  it.each(evaluate)('calcula: $name', ({ expression, result }) => {
    const evaluation = expressions.evaluate({ expression, scope });

    expect(evaluation).toMatchObject(expectedEvaluation(result));
  });

  it.each(check)('confere: $name', ({ expression, result }) => {
    const checked = expressions.check(expression);

    expect(checked).toMatchObject(expectedCheck(result));
  });
});
