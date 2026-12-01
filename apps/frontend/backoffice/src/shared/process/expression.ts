import { EXIT_DATA_KEY, NOTE_DATA_KEY } from './data-keys';
import { type ProcessPlan, type StepRef, stepKey, stepRefOf } from './plan';
import {
  type DataValue,
  NO_VALUES,
  type RunData,
  type StepData,
  type StepValues,
} from './run-data';

/** Nome, nas expressões, do grupo com os dados das etapas do nível: `etapas.<chave>.<campo>`. */
export const STEPS_ROOT = 'etapas';
/** Nome, nas expressões, do grupo com as entradas do subprocesso: `entrada.<chave>`. */
export const INPUT_ROOT = 'entrada';

/** Dados que uma expressão enxerga: as etapas do mesmo nível, pela chave, e as entradas do subprocesso. */
export interface ExpressionScope {
  readonly etapas: Readonly<Record<string, StepValues>>;
  readonly entrada: StepValues;
}

export interface EvaluateParams {
  readonly expression: string;
  readonly scope: ExpressionScope;
}

export interface Evaluated {
  readonly ok: true;
  readonly value: unknown;
}

export interface NotEvaluated {
  readonly ok: false;
  /** Motivo, pronto para a tela. */
  readonly message: string;
}

export type Evaluation = Evaluated | NotEvaluated;

/** Caminho de um dado citado numa expressão, como `['etapas', 'pedido', 'valor']`. */
export type DataPath = readonly string[];

export interface CheckedExpression {
  readonly ok: true;
  /** Dados que a expressão lê, sem repetição, na ordem em que aparecem. */
  readonly references: readonly DataPath[];
}

export interface BrokenExpression {
  readonly ok: false;
  /** Motivo, pronto para a tela. */
  readonly message: string;
  /** Coluna do erro, a partir de 1, quando a linguagem informa. */
  readonly column?: number;
}

export type ExpressionCheck = CheckedExpression | BrokenExpression;

/**
 * Porta da linguagem de expressão. O motor e as telas só conhecem isto; quem analisa e calcula é um adaptador, que
 * pode ser trocado sem mexer em quem usa.
 */
export interface ExpressionEngine {
  /** Calcula a expressão com os dados; o que não dá para calcular volta como valor, nunca como exceção. */
  readonly evaluate: (params: EvaluateParams) => Evaluation;
  /** Confere a escrita da expressão, sem calcular, e lista os dados que ela lê. */
  readonly check: (expression: string) => ExpressionCheck;
}

function offeredValues(stepData: StepData): StepValues {
  const offered: Record<string, DataValue> = { ...stepData.values };
  // NOTE: as chaves do motor vêm por último: um campo de versão antiga com o mesmo nome não as esconde.
  if (stepData.exit !== undefined) {
    offered[EXIT_DATA_KEY] = stepData.exit;
  }
  if (stepData.note !== undefined) {
    offered[NOTE_DATA_KEY] = stepData.note;
  }
  return offered;
}

export interface ScopeParams {
  /** Roteiro do nível em que a expressão é calculada. */
  readonly level: ProcessPlan;
  /** Endereço do subprocesso dono do nível; sem ele, o nível é a raiz. */
  readonly scope?: StepRef;
  readonly data: RunData;
}

/**
 * Dados que uma expressão do nível enxerga. Só entram as etapas do próprio nível que já deixaram dados: o que está
 * dentro de um subprocesso chega ao nível de fora pelas saídas dele, e o de fora chega para dentro pelas entradas.
 */
export function expressionScope(params: ScopeParams): ExpressionScope {
  const { level, scope, data } = params;
  const etapas: Record<string, StepValues> = {};
  for (const step of level.steps) {
    const stepData = data[stepRefOf({ scope, id: step.id })];
    if (stepData !== undefined) {
      etapas[stepKey(step)] = offeredValues(stepData);
    }
  }
  const owner = scope === undefined ? undefined : data[scope];
  return { etapas, entrada: owner?.inputs ?? NO_VALUES };
}

export interface RuleMet {
  readonly ok: true;
  readonly met: boolean;
}

export type RuleResult = RuleMet | NotEvaluated;

const NOT_A_CONDITION: NotEvaluated = {
  ok: false,
  message: 'A condição precisa resultar em verdadeiro ou falso.',
};

export interface ExpressionParams {
  readonly expressions: ExpressionEngine;
  readonly expression: string;
  readonly scope: ExpressionScope;
}

/** Calcula uma condição: só verdadeiro ou falso servem de resultado. */
export function evaluateRule(params: ExpressionParams): RuleResult {
  const { expressions, expression, scope } = params;
  const evaluation = expressions.evaluate({ expression, scope });
  if (!evaluation.ok) {
    return evaluation;
  }
  if (typeof evaluation.value !== 'boolean') {
    return NOT_A_CONDITION;
  }
  return { ok: true, met: evaluation.value };
}

export interface ValueFound {
  readonly ok: true;
  readonly value: DataValue;
}

export type ValueResult = ValueFound | NotEvaluated;

const NOT_A_VALUE: NotEvaluated = {
  ok: false,
  message: 'A expressão precisa resultar em texto, número ou verdadeiro/falso.',
};

/** Calcula um dado: texto, número finito ou verdadeiro/falso. */
export function evaluateValue(params: ExpressionParams): ValueResult {
  const { expressions, expression, scope } = params;
  const evaluation = expressions.evaluate({ expression, scope });
  if (!evaluation.ok) {
    return evaluation;
  }
  const { value } = evaluation;
  if (typeof value === 'string' || typeof value === 'boolean') {
    return { ok: true, value };
  }
  if (typeof value === 'number' && Number.isFinite(value)) {
    return { ok: true, value };
  }
  return NOT_A_VALUE;
}
