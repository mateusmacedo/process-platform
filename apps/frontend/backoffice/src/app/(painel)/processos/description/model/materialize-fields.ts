import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { FIELD_TYPES, fieldKey, type StepField } from '@/shared/process/fields';
import type { GraphNode } from '../../model/blocks';
import { toOperator } from '../../model/condition-builder';
import { writeFieldRule } from '../../model/field-visibility-rule';
import { itemKey } from './item-ref';
import {
  type Assembly,
  type AssemblyStage,
  findNode,
  identityFor,
  replaceNode,
  resolvedId,
} from './materialize-state';
import { literalFor, presenceOf } from './materialize-values';

interface Addition {
  readonly id: string;
  readonly operation: SuggestionOperation;
}

function newField({ id, operation }: Addition): StepField {
  const { label, fieldType, required, options, key } = operation;
  const type = FIELD_TYPES.find((known) => known === fieldType) ?? 'text';
  return {
    id,
    label,
    type,
    required,
    ...(options.length === 0 ? {} : { options }),
    ...(key === '' ? {} : { key }),
  };
}

export function addFields({ assembly, steps }: AssemblyStage): void {
  for (const { operation, sourceExcerpt } of steps) {
    if (operation.type !== 'addField') {
      continue;
    }
    const node = findNode({ assembly, nodeId: operation.nodeId });
    if (node === undefined) {
      continue;
    }
    const ref = { nodeId: operation.nodeId, fieldId: operation.id };
    const id = identityFor({ assembly, key: itemKey(ref) });
    const field = newField({ id, operation });
    const fields = [...(node.data.fields ?? []), field];
    replaceNode({
      assembly,
      node: { ...node, data: { ...node.data, fields } },
    });
    const { type: kind, label } = field;
    assembly.origins.push({ ref, id, kind, label, sourceExcerpt });
  }
}

export interface FieldReading {
  readonly assembly: Assembly;
  readonly node: GraphNode;
  /** O bloco como a operação o cita. */
  readonly nodeId: string;
  /** A chave ou o identificador do campo lido. */
  readonly dataKey: string;
}

export function readField({
  assembly,
  node,
  nodeId,
  dataKey,
}: FieldReading): StepField | undefined {
  const id = resolvedId({ assembly, ref: { nodeId, fieldId: dataKey } });
  return node.data.fields?.find(
    (field) => field.id === id || fieldKey(field) === dataKey,
  );
}

interface RuleWriting {
  readonly operation: SuggestionOperation;
  readonly read: StepField | undefined;
}

function visibilityRule({ operation, read }: RuleWriting): string | undefined {
  const { dataKey, operator, value } = operation;
  const name = read === undefined ? dataKey : fieldKey(read);
  const filled = presenceOf(operator);
  if (filled !== undefined) {
    return writeFieldRule({ kind: 'presence', name, filled });
  }
  const comparison = toOperator(operator);
  if (comparison === undefined) {
    return undefined;
  }
  return writeFieldRule({
    kind: 'compare',
    name,
    operator: comparison,
    value: literalFor({ type: read?.type, value }),
  });
}

export function applyFieldRules({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    if (operation.type !== 'setFieldRule') {
      continue;
    }
    const { nodeId, fieldId, dataKey, required } = operation;
    const node = findNode({ assembly, nodeId });
    if (node === undefined) {
      continue;
    }
    const id = resolvedId({ assembly, ref: { nodeId, fieldId } });
    const read = readField({ assembly, node, nodeId, dataKey });
    const visibleWhen = visibilityRule({ operation, read });
    const rule = visibleWhen === undefined ? {} : { visibleWhen };
    const fields = node.data.fields?.map((field) =>
      field.id === id ? { ...field, required, ...rule } : field,
    );
    replaceNode({
      assembly,
      node: { ...node, data: { ...node.data, fields } },
    });
  }
}
