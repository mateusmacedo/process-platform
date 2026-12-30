import {
  CelScalar,
  celEnv,
  celFunc,
  celMethod,
  listType,
  mapType,
  parse,
  plan,
} from '@bufbuild/cel';

import type { FormRuleEngine, FormRuleParams } from './form-visibility';

type ExpressionNode = ReturnType<typeof parse>['expr'];
type PlannedRule = ReturnType<typeof plan>;

/** Máximo de regras preparadas guardadas; ao passar, o cache recomeça. */
const PLAN_CACHE_LIMIT = 300;

// WHY: os mesmos tetos do backend (`ExpressionEngine`), para a tela não mostrar o que o serviço oculta nem travar a
// aba com compreensões aninhadas.
const MAX_RULE_LENGTH = 500;
const MAX_RULE_ITERATIONS = 10_000;

/** Função que conta as voltas; o `@` não se escreve numa regra. */
const COUNT_ITERATION = '@count_iteration';

/**
 * O que a regra pode usar da linguagem; o resto oculta o campo, e a validação do `process` já o aponta.
 *
 * WHY: fora desta lista as bibliotecas do painel e do backend divergem, como em `string(10)` e em `itens[0]`. A lista
 * é a mesma de `FormRuleFunctions.java`, e os casos comuns de `form-visibility-cases.json` provam cada item.
 */
const ALLOWED_FUNCTIONS: ReadonlySet<string> = new Set([
  '_==_',
  '_!=_',
  '_<_',
  '_<=_',
  '_>_',
  '_>=_',
  '_&&_',
  '_||_',
  '!_',
  '_?_:_',
  '_+_',
  '_-_',
  '_*_',
  '_/_',
  '-_',
  '@in',
  '@not_strictly_false',
  'size',
  'contains',
  'startsWith',
  'endsWith',
  'matches',
]);

const LIST = listType(CelScalar.DYN);
const MAP = mapType(CelScalar.STRING, CelScalar.DYN);

/**
 * WHY: o `size` da linguagem devolve inteiro, que não entra em conta com decimal; como no backend (`DecimalSizes`),
 * ele passa a devolver decimal.
 */
const DECIMAL_SIZES = [
  celFunc(
    'size',
    [CelScalar.STRING],
    CelScalar.DOUBLE,
    (text) => [...text].length,
  ),
  celMethod('size', CelScalar.STRING, [], CelScalar.DOUBLE, function () {
    return [...this].length;
  }),
  celFunc('size', [CelScalar.BYTES], CelScalar.DOUBLE, (bytes) => bytes.length),
  celMethod('size', CelScalar.BYTES, [], CelScalar.DOUBLE, function () {
    return this.length;
  }),
  celFunc('size', [LIST], CelScalar.DOUBLE, (list) => list.size),
  celMethod('size', LIST, [], CelScalar.DOUBLE, function () {
    return this.size;
  }),
  celFunc('size', [MAP], CelScalar.DOUBLE, (map) => map.size),
  celMethod('size', MAP, [], CelScalar.DOUBLE, function () {
    return this.size;
  }),
];

function childrenOf(node: ExpressionNode): (ExpressionNode | undefined)[] {
  const kind = node.exprKind;
  switch (kind.case) {
    case 'selectExpr':
      return [kind.value.operand];
    case 'callExpr':
      return [kind.value.target, ...kind.value.args];
    case 'listExpr':
      return kind.value.elements;
    case 'structExpr':
      return kind.value.entries.flatMap((entry) => [
        entry.keyKind.case === 'mapKey' ? entry.keyKind.value : undefined,
        entry.value,
      ]);
    case 'comprehensionExpr':
      return [
        kind.value.iterRange,
        kind.value.accuInit,
        kind.value.loopCondition,
        kind.value.loopStep,
        kind.value.result,
      ];
    default:
      return [];
  }
}

function isAllowed(node: ExpressionNode): boolean {
  const kind = node.exprKind;
  if (kind.case === 'callExpr') {
    return ALLOWED_FUNCTIONS.has(kind.value.function);
  }
  return kind.case !== 'structExpr' || kind.value.messageName === '';
}

function usesOnlyAllowed(node: ExpressionNode): boolean {
  return (
    isAllowed(node) &&
    childrenOf(node).every(
      (child) => child === undefined || usesOnlyAllowed(child),
    )
  );
}

/** A condição de um laço, contada a cada volta. */
function counted(condition: ExpressionNode): ExpressionNode {
  const call = parse('count(true)').expr;
  if (call.exprKind.case === 'callExpr') {
    call.exprKind.value.function = COUNT_ITERATION;
    call.exprKind.value.args = [condition];
  }
  return call;
}

function asDecimal(node: ExpressionNode): void {
  const kind = node.exprKind;
  if (kind.case !== 'constExpr') {
    return;
  }
  const constant = kind.value.constantKind;
  if (constant.case === 'int64Value' || constant.case === 'uint64Value') {
    kind.value.constantKind = {
      case: 'doubleValue',
      value: Number(constant.value),
    };
  }
}

/**
 * Ajusta a árvore antes do cálculo: todo inteiro vale como decimal e toda volta de laço é contada.
 *
 * WHY: os números dos campos são decimais e a linguagem não mistura inteiro com decimal numa conta; como no backend
 * (ADR 0019).
 */
function adapt(node: ExpressionNode): void {
  asDecimal(node);
  for (const child of childrenOf(node)) {
    if (child !== undefined) {
      adapt(child);
    }
  }
  const kind = node.exprKind;
  if (kind.case === 'comprehensionExpr' && kind.value.loopCondition) {
    kind.value.loopCondition = counted(kind.value.loopCondition);
  }
}

/**
 * Adaptador do CEL para a porta da regra de exibição.
 *
 * NOTE: a linguagem não tem laço livre nem acesso ao ambiente, então a regra não lê nada além das respostas.
 *
 * WHY: a biblioteca lança no erro de escrita e em alguns erros de cálculo; como qualquer resultado que não é
 * verdadeiro, eles ocultam o campo.
 *
 * WHY: passado o teto de voltas, a condição do laço responde `false`, que encerra cada laço sem passar por erro, que
 * o `||` e o `&&` absorveriam.
 */
function createCelFormRules(): FormRuleEngine {
  let iterations = 0;
  const countIteration = celFunc(
    COUNT_ITERATION,
    [CelScalar.BOOL],
    CelScalar.BOOL,
    (proceed) => {
      iterations += 1;
      return proceed && iterations <= MAX_RULE_ITERATIONS;
    },
  );
  const env = celEnv({ funcs: [...DECIMAL_SIZES, countIteration] });
  const planned = new Map<string, PlannedRule>();

  function prepare(rule: string): PlannedRule {
    const cached = planned.get(rule);
    if (cached !== undefined) {
      return cached;
    }
    const parsed = parse(rule);
    if (!usesOnlyAllowed(parsed.expr)) {
      throw new Error('A regra usa o que a exibição de um campo não aceita.');
    }
    adapt(parsed.expr);
    const prepared = plan(env, parsed);
    if (planned.size >= PLAN_CACHE_LIMIT) {
      planned.clear();
    }
    planned.set(rule, prepared);
    return prepared;
  }

  function matches({ rule, answers, row }: FormRuleParams): boolean {
    if (rule.length > MAX_RULE_LENGTH) {
      return false;
    }
    iterations = 0;
    try {
      const run = prepare(rule);
      const result = run({
        formulario: new Map(Object.entries(answers)),
        ...(row === undefined ? {} : { linha: new Map(Object.entries(row)) }),
      });
      return result === true && iterations <= MAX_RULE_ITERATIONS;
    } catch {
      return false;
    }
  }

  return { matches };
}

export const celFormRules: FormRuleEngine = createCelFormRules();
