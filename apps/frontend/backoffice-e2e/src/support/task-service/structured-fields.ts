/** A carga guardada como a tarefa a mostra: cada campo de dentro de um objeto vira um campo, com o caminho no nome. */
import { capturedDataKey, captureKeyOf } from '../execution/message-capture';
import type { JsonObject, StepDataRecord } from '../execution/records';
import { nodeAt, type StepFormParams, textOf } from '../execution/step-graph';

const ID_SEPARATOR = '.';
const LABEL_SEPARATOR = ': ';

function recordsOf(value: unknown): readonly JsonObject[] {
  return Array.isArray(value) ? value : [];
}

/** Um campo da estrutura, com o valor que a carga trouxe nele. */
interface StructuredValue {
  readonly id: string;
  readonly label: string;
  readonly schema: JsonObject;
  readonly value: unknown;
}

/** Os campos de um objeto da estrutura, com o caminho até ele no id e no nome de cada um. */
function membersOf({
  id,
  label,
  schema,
  value,
}: StructuredValue): readonly StructuredValue[] {
  const properties = (schema.properties ?? {}) as Record<string, JsonObject>;
  const values = (value ?? {}) as JsonObject;
  const members: StructuredValue[] = [];
  for (const [name, member] of Object.entries(properties)) {
    members.push({
      id: `${id}${name}`,
      label: `${label}${textOf(member.title) || name}`,
      schema: member,
      value: values[name],
    });
  }
  return members;
}

function leavesOf(parent: StructuredValue): readonly StructuredValue[] {
  const leaves: StructuredValue[] = [];
  for (const member of membersOf(parent)) {
    if (member.schema.type === 'object') {
      const { id, label } = member;
      const within = {
        ...member,
        id: `${id}${ID_SEPARATOR}`,
        label: `${label}${LABEL_SEPARATOR}`,
      };
      leaves.push(...leavesOf(within));
    } else {
      leaves.push(member);
    }
  }
  return leaves;
}

/** NOTE: a lista de valores e a data não são simuladas: a amostra que as usar precisa delas aqui. */
function notSimulated(id: string): Error {
  return new Error(`O e2e não mostra na tarefa o campo "${id}" da carga.`);
}

function simpleType({ id, schema }: StructuredValue): string {
  if (schema.format !== undefined) {
    throw notSimulated(id);
  }
  switch (schema.type) {
    case 'number':
      return 'number';
    case 'boolean':
      return 'checkbox';
    case 'string':
      return 'text';
    default:
      throw notSimulated(id);
  }
}

/** A lista de objetos vira um grupo, com uma linha por item. */
function groupOf({ id, label, schema, value }: StructuredValue): JsonObject {
  const root = {
    id: '',
    label: '',
    schema: (schema.items ?? {}) as JsonObject,
  };
  const columns = leavesOf({ ...root, value: {} });
  const rows: JsonObject[] = [];
  for (const item of recordsOf(value)) {
    const filled = leavesOf({ ...root, value: item }).filter(
      (cell) => cell.value !== undefined,
    );
    rows.push(Object.fromEntries(filled.map((cell) => [cell.id, cell.value])));
  }
  return {
    id,
    label,
    type: 'group',
    fields: columns.map((column) => ({
      id: column.id,
      label: column.label,
      type: simpleType(column),
    })),
    value: rows,
  };
}

function fieldOf(leaf: StructuredValue): JsonObject {
  const { id, label, schema, value } = leaf;
  if (schema.type !== 'array') {
    return { id, label, type: simpleType(leaf), value };
  }
  const items = (schema.items ?? {}) as JsonObject;
  if (items.type !== 'object') {
    throw notSimulated(id);
  }
  return groupOf(leaf);
}

/** A estrutura que a mensagem da etapa leva; `undefined` na etapa que não guarda carga com estrutura. */
function structureAt({
  document,
  step,
}: StepFormParams): JsonObject | undefined {
  const { node } = nodeAt({ document, step });
  if (node.type !== 'receive-task') {
    return undefined;
  }
  const declarations = (document.declarations ?? {}) as JsonObject;
  const message = recordsOf(declarations.messages).find(
    ({ id }) => id === node.data.messageRef,
  );
  const item = recordsOf(declarations.itemDefinitions).find(
    ({ id }) => id === message?.itemRef,
  );
  return item?.structure as JsonObject | undefined;
}

export interface CapturedPayload extends StepFormParams {
  readonly left: StepDataRecord;
}

/** Os campos da carga que a tarefa de recebimento guardou, na ordem da estrutura; `undefined` nas outras etapas. */
export function capturedFieldsOf({
  document,
  step,
  left,
}: CapturedPayload): readonly JsonObject[] | undefined {
  const structure = structureAt({ document, step });
  if (structure === undefined) {
    return undefined;
  }
  const captureKey = captureKeyOf(nodeAt({ document, step }).node.data);
  const payload: Record<string, unknown> = {};
  for (const field of Object.keys((structure.properties ?? {}) as JsonObject)) {
    payload[field] = left.values[capturedDataKey({ captureKey, field })];
  }
  const root = { id: '', label: '', schema: structure, value: payload };
  return leavesOf(root)
    .filter(({ value }) => value !== undefined)
    .map(fieldOf);
}
