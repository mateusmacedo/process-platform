import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { fieldKeys } from '@/shared/process/field-keys';
import { withLevel } from '../../description/model/materialize';
import {
  readSuggestedDuration,
  withDeadline,
} from '../../description/model/materialize-deadlines';
import {
  literalFor,
  presenceOf,
} from '../../description/model/materialize-values';
import {
  type DataSources,
  findOffered,
} from '../../description/model/offered-data';
import type { Branch, Graph, GraphNode } from '../../model/blocks';
import {
  type ConditionValue,
  readCondition,
  swapOperator,
  toOperator,
  writeCondition,
  writePresence,
} from '../../model/condition-builder';
import type { OfferedType } from '../../model/data-catalog';
import type { ProcessDocument } from '../../model/document';
import { STEPS_ROOT } from '../../model/expression-roots';
import { writeFieldRule } from '../../model/field-visibility-rule';
import { withPinnedKeys } from '../../model/pinned-keys';
import { graphAt } from '../../model/subprocess';
import type { RuleLocation } from './rule-target';

/** O dado que a operação cita, com as chaves que a expressão escreve. */
export interface CitedData {
  readonly nodeId: string;
  readonly stepKey: string;
  readonly dataKey: string;
  readonly fieldId?: string;
  readonly type?: OfferedType;
}

interface Writing extends DataSources {
  readonly graph: Graph;
  readonly operation: SuggestionOperation;
}

/**
 * O campo que a regra de exibição cita, sempre do próprio formulário (o servidor não lê o `dataNodeId` aqui).
 *
 * WHY: a regra escreve `formulario.<chave>`, então o `stepKey` vazio faz fixar só a chave do campo.
 */
function formData({ graph, operation }: Writing): CitedData | undefined {
  const { nodeId, dataKey } = operation;
  const fields =
    graph.nodes.find((node) => node.id === nodeId)?.data.fields ?? [];
  const keys = fieldKeys(fields);
  const field = fields.find(
    (item) => keys.get(item.id) === dataKey || item.id === dataKey,
  );
  if (field === undefined) {
    return undefined;
  }
  return {
    nodeId,
    stepKey: '',
    dataKey: keys.get(field.id) ?? dataKey,
    fieldId: field.id,
    type: field.type,
  };
}

function stepData(writing: Writing): CitedData | undefined {
  const { dataNodeId, dataKey } = writing.operation;
  const found = findOffered({ ...writing, nodeId: dataNodeId, dataKey });
  if (found === undefined) {
    return undefined;
  }
  const { step, data } = found;
  return {
    nodeId: dataNodeId,
    stepKey: step.key,
    dataKey: data?.key ?? dataKey,
    ...(data?.fieldId === undefined ? {} : { fieldId: data.fieldId }),
    ...(data === undefined ? {} : { type: data.type }),
  };
}

export function citedData(writing: Writing): CitedData | undefined {
  return writing.operation.type === 'setFieldRule'
    ? formData(writing)
    : stepData(writing);
}

interface Cited {
  readonly data: CitedData;
  readonly operation: SuggestionOperation;
}

function literalOf({ data, operation }: Cited): ConditionValue {
  return literalFor({ type: data.type, value: operation.value });
}

interface NodeChange {
  readonly graph: Graph;
  readonly node: GraphNode;
}

function replaceIn({ graph, node }: NodeChange): Graph {
  const nodes = graph.nodes.map((current) =>
    current.id === node.id ? node : current,
  );
  return { ...graph, nodes };
}

interface ConditionChange {
  readonly condition: string;
  /** Só a condição nova fixa a chave que cita. */
  readonly pins?: CitedData;
}

interface Rewriting extends Cited {
  readonly current: string;
}

function conditionChange({
  current,
  data,
  operation,
}: Rewriting): ConditionChange | undefined {
  const { stepKey, dataKey } = data;
  const filled = presenceOf(operation.operator);
  if (filled !== undefined) {
    const reference = `${STEPS_ROOT}.${stepKey}.${dataKey}`;
    const condition = writePresence({ reference, filled });
    return { condition, pins: data };
  }
  const operator = toOperator(operation.operator);
  if (operator === undefined) {
    return undefined;
  }
  const value = literalOf({ data, operation });
  const read = readCondition(current);
  const sameComparison =
    read?.stepKey === stepKey &&
    read.dataKey === dataKey &&
    String(read.value) === String(value);
  const swapped = sameComparison
    ? swapOperator({ expression: current, operator })
    : undefined;
  if (swapped !== undefined) {
    return { condition: swapped };
  }
  const condition = writeCondition({ stepKey, dataKey, operator, value });
  return { condition, pins: data };
}

function withCondition(writing: Writing): Graph {
  const { graph, operation } = writing;
  const { nodeId, branchId } = operation;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  const branch = node?.data.branches?.find((item) => item.id === branchId);
  const data = citedData(writing);
  if (node === undefined || branch === undefined || data === undefined) {
    return graph;
  }
  const current = branch.condition ?? '';
  const change = conditionChange({ current, data, operation });
  if (change === undefined || change.condition === current) {
    return graph;
  }
  const { condition, pins } = change;
  const branches = node.data.branches?.map(
    (item): Branch => (item === branch ? { ...item, condition } : item),
  );
  const changed = { ...node, data: { ...node.data, branches } };
  const written = replaceIn({ graph, node: changed });
  return pins === undefined
    ? written
    : withPinnedKeys({ graph: written, pick: pins });
}

function visibilityOf({ data, operation }: Cited): string | undefined {
  const name = data.dataKey;
  const filled = presenceOf(operation.operator);
  if (filled !== undefined) {
    return writeFieldRule({ kind: 'presence', name, filled });
  }
  const operator = toOperator(operation.operator);
  if (operator === undefined) {
    return undefined;
  }
  const value = literalOf({ data, operation });
  return writeFieldRule({ kind: 'compare', name, operator, value });
}

function withFieldRule({ graph, operation }: Writing): Graph {
  const { nodeId, fieldId, required } = operation;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  const field = node?.data.fields?.find((item) => item.id === fieldId);
  if (node === undefined || field === undefined) {
    return graph;
  }
  const data = citedData({ graph, operation });
  const visibleWhen =
    data === undefined ? undefined : visibilityOf({ data, operation });
  const sameRule =
    visibleWhen === undefined || visibleWhen === field.visibleWhen;
  if (sameRule && required === field.required) {
    return graph;
  }
  const rule = visibleWhen === undefined ? {} : { visibleWhen };
  const fields = node.data.fields?.map((item) =>
    item === field ? { ...item, ...rule, required } : item,
  );
  const changed = { ...node, data: { ...node.data, fields } };
  const written = replaceIn({ graph, node: changed });
  return data === undefined || visibleWhen === undefined
    ? written
    : withPinnedKeys({ graph: written, pick: data });
}

function withSuggestedDeadline({ graph, operation }: Writing): Graph {
  const node = graph.nodes.find(
    (candidate) => candidate.id === operation.nodeId,
  );
  const duration = readSuggestedDuration(operation.value);
  if (node === undefined || duration === undefined) {
    return graph;
  }
  const changed = withDeadline({ node, duration });
  return changed === node ? graph : replaceIn({ graph, node: changed });
}

const WRITERS: Partial<
  Record<SuggestionOperation['type'], (writing: Writing) => Graph>
> = {
  setBranchComparison: withCondition,
  setFieldRule: withFieldRule,
  setDeadline: withSuggestedDeadline,
};

export interface ApplyRuleParams
  extends Pick<RuleLocation, 'document' | 'levelPath'>,
    DataSources {
  /** `setBranchComparison`, `setFieldRule` ou `setDeadline`. */
  readonly operation: SuggestionOperation;
}

/**
 * O documento com a operação aplicada, para virar um passo só do histórico. Quando a condição atual lê o mesmo dado e
 * valor, troca apenas o operador; a condição ou a regra nova grava também a chave que ela cita. Sem nada a mudar,
 * devolve o mesmo `document`.
 */
export function applyRule({
  document,
  levelPath,
  operation,
  activityResult,
  declarations = document.declarations,
}: ApplyRuleParams): ProcessDocument {
  const level = graphAt({ root: document.graph, path: levelPath });
  const write = WRITERS[operation.type];
  if (level === undefined || write === undefined) {
    return document;
  }
  const after = write({
    graph: level,
    operation,
    activityResult,
    declarations,
  });
  return withLevel({ document, levelPath, before: level, after });
}
