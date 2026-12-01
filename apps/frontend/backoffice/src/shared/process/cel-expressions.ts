import { celEnv, isCelError, parse, plan } from '@bufbuild/cel';

import type {
  BrokenExpression,
  DataPath,
  EvaluateParams,
  Evaluation,
  ExpressionCheck,
  ExpressionEngine,
  NotEvaluated,
} from './expression';

type ParsedExpression = ReturnType<typeof parse>;
type ExpressionNode = ParsedExpression['expr'];
type PlannedExpression = ReturnType<typeof plan>;

/** Máximo de expressões preparadas guardadas; ao passar, o cache recomeça. */
const PLAN_CACHE_LIMIT = 300;

const NOT_COMPUTED = 'A expressão não pôde ser calculada.';
const BADLY_WRITTEN = 'A expressão tem um erro de escrita';

const TYPE_NAMES: Readonly<Record<string, string>> = {
  double: 'número',
  int: 'número',
  uint: 'número',
  string: 'texto',
  bool: 'verdadeiro/falso',
  null_type: 'vazio',
  map: 'grupo de dados',
  list: 'lista',
};

const OPERATOR_NAMES: Readonly<Record<string, string>> = {
  '_+_': '+',
  '_-_': '-',
  '_*_': '*',
  '_/_': '/',
  '_%_': '%',
  '_<_': '<',
  '_<=_': '<=',
  '_>_': '>',
  '_>=_': '>=',
  '_==_': '==',
  '_!=_': '!=',
  '_&&_': '&&',
  '_||_': '||',
  '!_': '!',
  '-_': '-',
  '@in': 'in',
};

function childrenOf(node: ExpressionNode): readonly ExpressionNode[] {
  const kind = node.exprKind;
  const children: (ExpressionNode | undefined)[] = [];
  if (kind.case === 'selectExpr') {
    children.push(kind.value.operand);
  } else if (kind.case === 'callExpr') {
    children.push(kind.value.target, ...kind.value.args);
  } else if (kind.case === 'listExpr') {
    children.push(...kind.value.elements);
  } else if (kind.case === 'structExpr') {
    for (const entry of kind.value.entries) {
      if (entry.keyKind.case === 'mapKey') {
        children.push(entry.keyKind.value);
      }
      children.push(entry.value);
    }
  } else if (kind.case === 'comprehensionExpr') {
    const loop = kind.value;
    children.push(
      loop.iterRange,
      loop.accuInit,
      loop.loopCondition,
      loop.loopStep,
      loop.result,
    );
  }
  const present: ExpressionNode[] = [];
  for (const child of children) {
    if (child !== undefined) {
      present.push(child);
    }
  }
  return present;
}

/**
 * Trata todo número inteiro escrito na expressão como decimal.
 *
 * WHY: os números dos campos são decimais, e a linguagem não mistura inteiro com decimal numa conta: `valor * 2`
 * falharia, e a pessoa teria de escrever `valor * 2.0`. Quem reavaliar a expressão fora do painel aplica a mesma
 * regra.
 */
function asDecimals(node: ExpressionNode): void {
  const kind = node.exprKind;
  if (kind.case === 'constExpr') {
    const constant = kind.value.constantKind;
    if (constant.case === 'int64Value' || constant.case === 'uint64Value') {
      kind.value.constantKind = {
        case: 'doubleValue',
        value: Number(constant.value),
      };
    }
    return;
  }
  for (const child of childrenOf(node)) {
    asDecimals(child);
  }
}

/** Caminho lido por uma sequência de `a.b.c`; `undefined` quando a base não é um nome. */
function pathOf(node: ExpressionNode): string[] | undefined {
  const fields: string[] = [];
  let current = node;
  while (current.exprKind.case === 'selectExpr') {
    fields.unshift(current.exprKind.value.field);
    const { operand } = current.exprKind.value;
    if (operand === undefined) {
      return undefined;
    }
    current = operand;
  }
  if (current.exprKind.case !== 'identExpr') {
    return undefined;
  }
  return [current.exprKind.value.name, ...fields];
}

interface CollectParams {
  readonly node: ExpressionNode;
  /** Caminhos já achados, pela forma `a.b.c`. */
  readonly found: Map<string, DataPath>;
}

function collectReferences(params: CollectParams): void {
  const { node, found } = params;
  const kind = node.exprKind.case;
  if (kind === 'selectExpr' || kind === 'identExpr') {
    const path = pathOf(node);
    if (path !== undefined) {
      found.set(path.join('.'), path);
      return;
    }
  }
  for (const child of childrenOf(node)) {
    collectReferences({ node: child, found });
  }
}

const PARSE_ERROR = /^<input>:\d+:(\d+): /;

function parseFailure(error: unknown): BrokenExpression {
  const text = error instanceof Error ? error.message : '';
  const match = PARSE_ERROR.exec(text);
  if (match === null) {
    return { ok: false, message: `${BADLY_WRITTEN}.` };
  }
  const column = Number(match[1]);
  return {
    ok: false,
    message: `${BADLY_WRITTEN} perto da posição ${column}.`,
    column,
  };
}

const MISSING_DATA = /^field not found: (.+)$/;
const NO_OVERLOAD =
  /^found no matching overload for '([^']+)' applied to '\(([^)]*)\)'$/;

function typeName(type: string): string {
  return TYPE_NAMES[type.trim()] ?? type.trim();
}

/** Motivo da falha de cálculo em português, a partir da mensagem da biblioteca. */
function failureMessage(text: string): string {
  const missing = MISSING_DATA.exec(text);
  if (missing !== null) {
    return `O dado "${missing[1]}" não existe ou ainda não foi preenchido.`;
  }
  const overload = NO_OVERLOAD.exec(text);
  if (overload !== null) {
    const operator = OPERATOR_NAMES[overload[1]] ?? overload[1];
    const types = overload[2].split(',').map(typeName).join(' e ');
    return `A operação "${operator}" não aceita ${types}.`;
  }
  if (text.includes('divide by zero') || text.includes('division by zero')) {
    return 'A expressão divide por zero.';
  }
  return NOT_COMPUTED;
}

function notEvaluated(error: unknown): NotEvaluated {
  const text = error instanceof Error ? error.message : '';
  if (PARSE_ERROR.test(text)) {
    return { ok: false, message: parseFailure(error).message };
  }
  return { ok: false, message: failureMessage(text) };
}

/** Valor do resultado em tipos do JavaScript: o inteiro da linguagem vira número comum. */
function plainValue(value: unknown): unknown {
  return typeof value === 'bigint' ? Number(value) : value;
}

/**
 * Adaptador do CEL (Common Expression Language) para a porta de expressões.
 *
 * NOTE: a linguagem não tem laço nem acesso ao ambiente, então uma expressão escrita pela pessoa não trava a tela
 * nem lê nada além dos dados passados. A decisão e as regras do dialeto estão no ADR 0019.
 */
export function createCelExpressions(): ExpressionEngine {
  const env = celEnv();
  const planned = new Map<string, PlannedExpression>();

  function prepare(expression: string): PlannedExpression {
    const cached = planned.get(expression);
    if (cached !== undefined) {
      return cached;
    }
    const parsed = parse(expression);
    asDecimals(parsed.expr);
    const prepared = plan(env, parsed);
    if (planned.size >= PLAN_CACHE_LIMIT) {
      planned.clear();
    }
    planned.set(expression, prepared);
    return prepared;
  }

  function evaluate(params: EvaluateParams): Evaluation {
    const { expression, scope } = params;
    try {
      const run = prepare(expression);
      const result = run({ etapas: scope.etapas, entrada: scope.entrada });
      if (isCelError(result)) {
        return notEvaluated(result);
      }
      return { ok: true, value: plainValue(result) };
    } catch (error) {
      // WHY: a biblioteca lança no erro de escrita e em alguns erros de cálculo; para quem chama, os dois são o
      // mesmo "não deu para calcular", e a tela mostra o motivo.
      return notEvaluated(error);
    }
  }

  function check(expression: string): ExpressionCheck {
    let parsed: ParsedExpression;
    try {
      parsed = parse(expression);
    } catch (error) {
      return parseFailure(error);
    }
    const found = new Map<string, DataPath>();
    collectReferences({ node: parsed.expr, found });
    return { ok: true, references: [...found.values()] };
  }

  return { evaluate, check };
}

/** Linguagem de expressão do painel, com as expressões preparadas guardadas entre uma avaliação e outra. */
export const celExpressions: ExpressionEngine = createCelExpressions();
