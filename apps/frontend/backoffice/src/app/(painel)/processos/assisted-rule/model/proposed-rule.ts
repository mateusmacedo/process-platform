import type {
  SuggestionOperation,
  SuggestionPart,
  UnguaranteedData,
} from '@/shared/api/assistance-contract';
import { toPartContent } from '@/shared/api/assistance-contract-readers';
import type { DataSources } from '../../description/model/offered-data';
import { blockName, kindOf } from '../../model/block-specs';
import type { Graph, GraphNode } from '../../model/blocks';
import type { ProcessDocument } from '../../model/document';
import { graphAt } from '../../model/subprocess';
import { applyRule, citedData } from './apply-rule';
import { currentRule } from './current-rule';
import type { RuleLocation, RuleTarget } from './rule-target';

export interface ProposedRuleParams extends RuleLocation, DataSources {
  readonly parts: readonly SuggestionPart[];
  readonly unguaranteedData?: readonly UnguaranteedData[];
}

/** O número que o servidor leu, junto do que a pessoa escreveu. */
export interface InterpretedValue {
  /** Em `pt-BR`: `1.000` para o `1000` da operação. */
  readonly value: string;
  readonly sourceExcerpt: string;
}

export interface RequiredChange {
  readonly before: boolean;
  readonly after: boolean;
}

/** O que a tela mostra antes do aplicar. */
export interface ProposedRule {
  /** A frase da regra, da parte que traz a operação. */
  readonly understanding: string;
  /** No mesmo formato do `text` de `CurrentRule`. */
  readonly before: string;
  readonly after: string;
  /** Só no campo. */
  readonly required?: RequiredChange;
  /** Só quando o dado comparado é numérico. */
  readonly interpreted?: InterpretedValue;
  /** Um aviso por dado de bloco que pode não ter rodado. */
  readonly warnings: readonly string[];
  /** A decisão não está em "Decidir sozinho", e sem isso a condição não vale. */
  readonly needsAutomaticDecision: boolean;
  /** O documento do aplicar. */
  readonly document: ProcessDocument;
}

const OPERATION_OF_TARGET = {
  branch: 'setBranchComparison',
  field: 'setFieldRule',
  deadline: 'setDeadline',
} as const;

interface Addressed {
  readonly target: RuleTarget;
  readonly operation: SuggestionOperation;
}

function isAbout({ target, operation }: Addressed): boolean {
  if (
    operation.type !== OPERATION_OF_TARGET[target.kind] ||
    operation.nodeId !== target.nodeId
  ) {
    return false;
  }
  if (target.kind === 'branch') {
    return operation.branchId === target.branchId;
  }
  return target.kind !== 'field' || operation.fieldId === target.fieldId;
}

interface ProposedOperation {
  readonly operation: SuggestionOperation;
  readonly part: SuggestionPart;
}

interface Search {
  readonly target: RuleTarget;
  readonly parts: readonly SuggestionPart[];
}

/** A da última parte que fala do elemento, que é a revisão quando há uma. */
function proposedOperation({
  target,
  parts,
}: Search): ProposedOperation | undefined {
  for (const part of [...parts].reverse()) {
    const [operation] = toPartContent(part.content).operations;
    if (operation !== undefined && isAbout({ target, operation })) {
      return { operation, part };
    }
  }
  return undefined;
}

function ruleText(location: RuleLocation): string {
  const rule = currentRule(location);
  return rule === undefined || rule.kind === 'default-branch' ? '' : rule.text;
}

interface FieldProposal {
  readonly node: GraphNode;
  readonly target: RuleTarget;
  readonly operation: SuggestionOperation;
}

function requiredChange({
  node,
  target,
  operation,
}: FieldProposal): RequiredChange | undefined {
  if (target.kind !== 'field') {
    return undefined;
  }
  const field = node.data.fields?.find((item) => item.id === target.fieldId);
  return field === undefined
    ? undefined
    : { before: field.required, after: operation.required };
}

interface Interpreting extends ProposedOperation, DataSources {
  readonly level: Graph;
}

function interpretedValue({
  level,
  operation,
  part,
  activityResult,
  declarations,
}: Interpreting): InterpretedValue | undefined {
  const amount = Number(operation.value);
  const numeric =
    citedData({ graph: level, operation, activityResult, declarations })
      ?.type === 'number' &&
    operation.value !== '' &&
    Number.isFinite(amount);
  if (!numeric) {
    return undefined;
  }
  const value = amount.toLocaleString('pt-BR', { maximumFractionDigits: 20 });
  return { value, sourceExcerpt: part.sourceExcerpt };
}

interface Warning {
  readonly level: Graph;
  readonly target: RuleTarget;
  readonly unguaranteedData: readonly UnguaranteedData[];
}

function warningsFor({
  level,
  target,
  unguaranteedData,
}: Warning): readonly string[] {
  if (target.kind !== 'branch') {
    return [];
  }
  const warnings = new Set<string>();
  for (const data of unguaranteedData) {
    if (data.nodeId !== target.nodeId || data.branchId !== target.branchId) {
      continue;
    }
    const source = level.nodes.find((node) => node.id === data.dataNodeId);
    const name = source === undefined ? data.dataKey : blockName(source);
    warnings.add(
      `O bloco ${name} pode não ter rodado neste caminho; sem o dado, a escolha fica com uma pessoa`,
    );
  }
  return [...warnings];
}

/** `undefined` enquanto as partes não trazem operação para o elemento. */
export function proposedRule(
  params: ProposedRuleParams,
): ProposedRule | undefined {
  const { document, levelPath, target, parts, unguaranteedData = [] } = params;
  const found = proposedOperation({ target, parts });
  const level = graphAt({ root: document.graph, path: levelPath });
  const node = level?.nodes.find((candidate) => candidate.id === target.nodeId);
  if (found === undefined || level === undefined || node === undefined) {
    return undefined;
  }
  const { operation, part } = found;
  const { activityResult, declarations = document.declarations } = params;
  const sources = { activityResult, declarations };
  const after = applyRule({ ...sources, document, levelPath, operation });
  const required = requiredChange({ node, target, operation });
  const interpreted = interpretedValue({
    ...sources,
    level,
    operation,
    part,
  });
  return {
    understanding: part.understanding,
    before: ruleText({ document, levelPath, target }),
    after: ruleText({ document: after, levelPath, target }),
    ...(required === undefined ? {} : { required }),
    ...(interpreted === undefined ? {} : { interpreted }),
    warnings: warningsFor({ level, target, unguaranteedData }),
    needsAutomaticDecision:
      target.kind === 'branch' &&
      kindOf(node) === 'decision' &&
      node.data.automatic !== true,
    document: after,
  };
}
