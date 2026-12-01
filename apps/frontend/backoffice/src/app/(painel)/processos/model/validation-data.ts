import { celExpressions } from '@/shared/process/cel-expressions';
import { isDataKey, STEP_DATA_KEYS } from '@/shared/process/data-keys';
import {
  type DataPath,
  INPUT_ROOT,
  STEPS_ROOT,
} from '@/shared/process/expression';

import {
  blockName,
  type DataMapping,
  type Graph,
  type GraphNode,
  kindOf,
} from './blocks';
import { FIELDS_BY_KIND } from './conversion';
import {
  hasDataKey,
  type OfferedStep,
  offeredSteps,
  upstreamIds,
} from './data-catalog';
import type { IssueSeverity, ProcessIssue } from './issues';
import { stepFieldName } from './step-fields';

const KEY_FORMAT_TEXT =
  'use letras minúsculas, números e "_", começando por letra';

/** O que uma expressão de um lugar do canvas consegue ler. */
interface DataContext {
  readonly steps: readonly OfferedStep[];
  /** Entradas declaradas pelo subprocesso dono do canvas; `undefined` no canvas principal, que não tem entradas. */
  readonly inputs: ReadonlySet<string> | undefined;
  /** Blocos por onde o fluxo pode ter passado antes; `undefined` quando a ordem não importa. */
  readonly upstream?: ReadonlySet<string>;
}

interface Finding {
  readonly severity: IssueSeverity;
  readonly text: string;
}

function error(text: string): Finding {
  return { severity: 'error', text };
}

interface ReferenceParams {
  readonly path: DataPath;
  readonly context: DataContext;
}

function inputFinding(params: ReferenceParams): Finding | undefined {
  const { path, context } = params;
  const [, key] = path;
  if (context.inputs === undefined) {
    return error(`"${INPUT_ROOT}" só existe dentro de um subprocesso`);
  }
  if (key === undefined) {
    return error(`leia uma entrada como ${INPUT_ROOT}.<dado>`);
  }
  if (!context.inputs.has(key)) {
    return error(`o subprocesso não declara a entrada "${key}"`);
  }
  return undefined;
}

function stepFinding(params: ReferenceParams): Finding | undefined {
  const { path, context } = params;
  const [, stepKey, dataKey] = path;
  if (stepKey === undefined || dataKey === undefined) {
    return error(`leia um dado como ${STEPS_ROOT}.<bloco>.<dado>`);
  }
  const step = context.steps.find((candidate) => candidate.key === stepKey);
  if (step === undefined) {
    return error(`não existe bloco com a chave "${stepKey}"`);
  }
  const offered = step.data.some((item) => item.key === dataKey);
  if (!offered) {
    return error(`o bloco ${step.name} não tem o dado "${dataKey}"`);
  }
  const { upstream } = context;
  if (upstream !== undefined && !upstream.has(step.nodeId)) {
    return {
      severity: 'warning',
      text: `o bloco ${step.name} pode não ter rodado antes`,
    };
  }
  return undefined;
}

function referenceFinding(params: ReferenceParams): Finding | undefined {
  const [root] = params.path;
  if (root === STEPS_ROOT) {
    return stepFinding(params);
  }
  if (root === INPUT_ROOT) {
    return inputFinding(params);
  }
  return error(
    `"${root}" não é um dado conhecido; use ${STEPS_ROOT}.<bloco>.<dado>`,
  );
}

interface ExpressionParams {
  readonly expression: string;
  readonly context: DataContext;
}

/** O primeiro problema da expressão: o erro de escrita, depois o primeiro dado errado e, por fim, o primeiro aviso. */
export function expressionFinding(
  params: ExpressionParams,
): Finding | undefined {
  const { expression, context } = params;
  const check = celExpressions.check(expression);
  if (!check.ok) {
    return error(check.message.replace(/\.$/, ''));
  }
  let warning: Finding | undefined;
  for (const path of check.references) {
    const finding = referenceFinding({ path, context });
    if (finding?.severity === 'error') {
      return finding;
    }
    warning = warning ?? finding;
  }
  return warning;
}

interface IssueParams {
  readonly node: GraphNode;
  readonly code: string;
  /** O que identifica o item do bloco a que o problema se refere: o campo, o ramo, a entrada. */
  readonly itemId?: string;
  readonly severity?: IssueSeverity;
  readonly text: string;
  readonly branchId?: string;
}

function issueOf(params: IssueParams): ProcessIssue {
  const { node, code, itemId, severity = 'error', text, branchId } = params;
  const suffix = itemId === undefined ? '' : `:${itemId}`;
  return {
    key: `${code}:${node.id}${suffix}`,
    nodeId: node.id,
    severity,
    message: `${blockName(node)}: ${text}.`,
    ...(branchId === undefined ? {} : { branchId }),
  };
}

interface CheckedParams extends ExpressionParams {
  readonly node: GraphNode;
  readonly code: string;
  readonly itemId: string;
  /** Onde a expressão está, como "a condição do ramo Alto". */
  readonly where: string;
  readonly branchId?: string;
}

function checkedExpression(params: CheckedParams): ProcessIssue[] {
  const { node, code, itemId, where, branchId } = params;
  const finding = expressionFinding(params);
  if (finding === undefined) {
    return [];
  }
  const text = `${where}: ${finding.text}`;
  const { severity } = finding;
  return [issueOf({ node, code, itemId, severity, text, branchId })];
}

/** Chaves escritas por mais de um bloco do canvas. */
function repeatedKeys(graph: Graph): ReadonlySet<string> {
  const seen = new Set<string>();
  const repeated = new Set<string>();
  for (const node of graph.nodes) {
    const key = node.data.key?.trim();
    if (!hasDataKey(kindOf(node)) || !isDataKey(key)) {
      continue;
    }
    if (seen.has(key)) {
      repeated.add(key);
    }
    seen.add(key);
  }
  return repeated;
}

interface KeyParams {
  readonly node: GraphNode;
  readonly repeated: ReadonlySet<string>;
}

function blockKeyIssues(params: KeyParams): ProcessIssue[] {
  const { node, repeated } = params;
  const key = node.data.key?.trim();
  if (!hasDataKey(kindOf(node)) || key === undefined || key === '') {
    return [];
  }
  if (!isDataKey(key)) {
    const text = `a chave "${key}" não serve; ${KEY_FORMAT_TEXT}`;
    return [issueOf({ node, code: 'data-key-format', text })];
  }
  if (repeated.has(key)) {
    const text = `a chave "${key}" é usada por mais de um bloco`;
    return [issueOf({ node, code: 'data-key-repeated', text })];
  }
  return [];
}

function fieldKeyIssues(node: GraphNode): ProcessIssue[] {
  const issues: ProcessIssue[] = [];
  const seen = new Set<string>();
  let position = 0;
  for (const field of node.data.fields ?? []) {
    position += 1;
    const key = field.key?.trim();
    if (key === undefined || key === '') {
      continue;
    }
    const name = stepFieldName({ field, position });
    const itemId = field.id;
    if (!isDataKey(key)) {
      const text = `a chave "${key}" do campo ${name} não serve; ${KEY_FORMAT_TEXT}`;
      issues.push(issueOf({ node, code: 'field-key-format', itemId, text }));
    } else if (STEP_DATA_KEYS.includes(key)) {
      const text = `a chave "${key}" do campo ${name} é reservada`;
      issues.push(issueOf({ node, code: 'field-key-reserved', itemId, text }));
    } else if (seen.has(key)) {
      const text = `a chave "${key}" é usada por mais de um campo`;
      issues.push(issueOf({ node, code: 'field-key-repeated', itemId, text }));
    }
    seen.add(key);
  }
  return issues;
}

interface NodeDataParams {
  readonly node: GraphNode;
  readonly context: DataContext;
}

function initialIssues(params: NodeDataParams): ProcessIssue[] {
  const { node, context } = params;
  const issues: ProcessIssue[] = [];
  let position = 0;
  for (const field of node.data.fields ?? []) {
    position += 1;
    const expression = field.initial?.trim();
    if (expression === undefined || expression === '') {
      continue;
    }
    const name = stepFieldName({ field, position });
    issues.push(
      ...checkedExpression({
        node,
        code: 'field-initial',
        itemId: field.id,
        where: `o valor inicial do campo ${name}`,
        expression,
        context,
      }),
    );
  }
  return issues;
}

function ruleIssues(params: NodeDataParams): ProcessIssue[] {
  const { node, context } = params;
  if (node.data.automatic !== true) {
    return [];
  }
  const issues: ProcessIssue[] = [];
  const { branches = [], defaultBranchId } = node.data;
  for (const branch of branches) {
    if (branch.id === defaultBranchId) {
      continue;
    }
    const name = branch.label.trim() || 'sem nome';
    const expression = branch.condition?.trim();
    if (expression === undefined || expression === '') {
      const text = `o ramo ${name} precisa de uma condição para a decisão seguir sozinha`;
      issues.push(
        issueOf({
          node,
          code: 'rule-missing',
          itemId: branch.id,
          text,
          branchId: branch.id,
        }),
      );
      continue;
    }
    issues.push(
      ...checkedExpression({
        node,
        code: 'rule-condition',
        itemId: branch.id,
        where: `a condição do ramo ${name}`,
        expression,
        context,
        branchId: branch.id,
      }),
    );
  }
  const hasDefault = branches.some((branch) => branch.id === defaultBranchId);
  if (!hasDefault) {
    issues.push(
      issueOf({
        node,
        code: 'rule-no-default',
        severity: 'warning',
        text: 'sem caminho padrão, uma pessoa escolhe quando nenhuma condição for atendida',
      }),
    );
  }
  return issues;
}

interface MappingsParams extends NodeDataParams {
  readonly mappings: readonly DataMapping[];
  /** "entrada" ou "saída", para as mensagens. */
  readonly noun: string;
  readonly code: string;
}

function mappingIssues(params: MappingsParams): ProcessIssue[] {
  const { node, context, mappings, noun, code } = params;
  const issues: ProcessIssue[] = [];
  const seen = new Set<string>();
  let position = 0;
  for (const mapping of mappings) {
    position += 1;
    const key = mapping.key.trim();
    const itemId = mapping.id;
    const name = key === '' ? `${noun} ${position}` : `${noun} "${key}"`;
    if (!isDataKey(key)) {
      const text = `a ${name} precisa de uma chave; ${KEY_FORMAT_TEXT}`;
      issues.push(issueOf({ node, code: `${code}-key`, itemId, text }));
    } else if (seen.has(key)) {
      const text = `a chave "${key}" é usada por mais de uma ${noun}`;
      issues.push(issueOf({ node, code: `${code}-repeated`, itemId, text }));
    }
    seen.add(key);
    const expression = mapping.expression.trim();
    if (expression === '') {
      const text = `a ${name} precisa de uma expressão`;
      issues.push(issueOf({ node, code: `${code}-blank`, itemId, text }));
      continue;
    }
    issues.push(
      ...checkedExpression({
        node,
        code: `${code}-expression`,
        itemId,
        where: `a ${name}`,
        expression,
        context,
      }),
    );
  }
  return issues;
}

/** Entradas que o subprocesso declara com chave válida. */
export function declaredInputs(node: GraphNode): ReadonlySet<string> {
  const keys = new Set<string>();
  for (const mapping of node.data.dataInputs ?? []) {
    const key = mapping.key.trim();
    if (isDataKey(key)) {
      keys.add(key);
    }
  }
  return keys;
}

function subprocessIssues(params: NodeDataParams): ProcessIssue[] {
  const { node, context } = params;
  if (kindOf(node) !== 'subprocess') {
    return [];
  }
  const inputs = mappingIssues({
    node,
    context,
    mappings: node.data.dataInputs ?? [],
    noun: 'entrada',
    code: 'data-input',
  });
  const inner = node.data.process;
  // NOTE: a saída é calculada quando o canvas interno termina: lê qualquer bloco de dentro, sem ordem a conferir.
  const innerContext: DataContext = {
    steps: inner === undefined ? [] : offeredSteps(inner),
    inputs: declaredInputs(node),
  };
  const outputs = mappingIssues({
    node,
    context: innerContext,
    mappings: node.data.dataOutputs ?? [],
    noun: 'saída',
    code: 'data-output',
  });
  return [...inputs, ...outputs];
}

export interface DataIssuesParams {
  readonly graph: Graph;
  /** Subprocesso dono do canvas; sem ele, o canvas é o principal. */
  readonly owner?: GraphNode;
}

/**
 * Problemas dos dados que passam de um bloco a outro: chaves que não servem ou se repetem e expressões com erro de
 * escrita ou que leem um dado que não existe.
 */
export function dataIssues(params: DataIssuesParams): ProcessIssue[] {
  const { graph, owner } = params;
  const steps = offeredSteps(graph);
  const inputs = owner === undefined ? undefined : declaredInputs(owner);
  const repeated = repeatedKeys(graph);
  const issues: ProcessIssue[] = [];
  for (const node of graph.nodes) {
    const kind = kindOf(node);
    issues.push(...blockKeyIssues({ node, repeated }));
    if (!FIELDS_BY_KIND[kind].includes('key')) {
      continue;
    }
    const upstream = upstreamIds({ graph, nodeId: node.id });
    const context: DataContext = { steps, inputs, upstream };
    issues.push(...fieldKeyIssues(node));
    issues.push(...initialIssues({ node, context }));
    issues.push(...ruleIssues({ node, context }));
    issues.push(...subprocessIssues({ node, context }));
  }
  return issues;
}
