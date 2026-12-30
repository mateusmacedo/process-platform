import { raisedByPerson } from './boundary-triggers';
import type {
  ExceptionRecord,
  FieldCheckRecord,
  FieldRecord,
  FieldType,
  FileRulesRecord,
  JsonObject,
  ListItemType,
  OptionRecord,
  StepFormRecord,
  SubfieldRecord,
} from './records';
import {
  type GraphNode,
  type NodeAt,
  nodeAt,
  type StepFormParams,
  textOf,
} from './step-graph';

/** Os tipos de bloco que viram tarefa, como o `nodeKind` do OpenAPI do `task`. */
const TASK_NODE_KINDS = new Set([
  'task',
  'human-task',
  'approval',
  'decision',
  'inclusive-split',
  'subprocess',
  'automated-task',
  'send-message',
  'timer',
  'wait-event',
  'for-each',
]);

/** O teto do "para cada" que o processo aceita; fora dele, o rascunho simulado abre um item por vez. */
const MIN_CONCURRENCY = 1;

const MAX_CONCURRENCY = 100;

const CHOSEN_KINDS = new Set(['approval', 'decision', 'inclusive-split']);

const APPROVAL_CHOICES: readonly OptionRecord[] = [
  { id: 'approved', name: 'Aprovado' },
  { id: 'rejected', name: 'Rejeitado' },
];

const FIELD_TYPES: readonly FieldType[] = [
  'text',
  'long-text',
  'number',
  'date',
  'choice',
  'checkbox',
  'list',
  'group',
  'file',
];

const ITEM_TYPES: readonly ListItemType[] = ['text', 'number', 'date'];

function choicesOf(node: GraphNode): OptionRecord[] {
  if (node.type === 'approval') {
    return [...APPROVAL_CHOICES];
  }
  const branches = Array.isArray(node.data.branches) ? node.data.branches : [];
  const choices: OptionRecord[] = [];
  for (const branch of branches as readonly JsonObject[]) {
    choices.push({ id: textOf(branch.id), name: textOf(branch.label) });
  }
  return choices;
}

/** Os blocos das bordas presas à atividade, na ordem do desenho. */
export function boundariesOf({ graph, node }: NodeAt): readonly GraphNode[] {
  return graph.nodes.filter(
    (candidate) =>
      candidate.type === 'exception' && candidate.parentId === node.id,
  );
}

export function exceptionOf(boundary: GraphNode): ExceptionRecord {
  return {
    id: boundary.id,
    name: textOf(boundary.data.label),
    interrupting: boundary.data.interrupting !== false,
  };
}

/** As bordas presas ao bloco, na ordem do desenho. */
export function exceptionsOf(at: NodeAt): ExceptionRecord[] {
  return boundariesOf(at).map(exceptionOf);
}

/** As bordas que a tarefa oferece à pessoa: a de tempo, a de sinal e a de mensagem disparam sozinhas. */
function raisableOf(at: NodeAt): ExceptionRecord[] {
  return boundariesOf(at).filter(raisedByPerson).map(exceptionOf);
}

function fieldTypeOf(value: unknown): FieldType {
  return FIELD_TYPES.find((type) => type === value) ?? 'text';
}

/** O tipo dos itens da lista de valores, só nela; o `task` não devolve a chave nos outros tipos. */
function itemTypeOf(field: JsonObject): Pick<FieldRecord, 'itemType'> {
  const itemType = ITEM_TYPES.find((type) => type === field.itemType);
  return field.type === 'list' && itemType !== undefined ? { itemType } : {};
}

/** O que o campo de arquivo aceita, só nele. */
function fileRulesOf(field: JsonObject): Pick<FieldRecord, 'file'> {
  return field.type === 'file' ? { file: field.file as FileRulesRecord } : {};
}

/** A conferência por API, só no campo de texto que a tem. */
function checkOf(field: JsonObject): Pick<FieldRecord, 'check'> {
  return field.type === 'text' && field.check !== undefined
    ? { check: field.check as FieldCheckRecord }
    : {};
}

function ruleOf(field: JsonObject): string {
  return textOf(field.visibleWhen).trim();
}

/** A chave e a regra do campo, que só viajam no formulário em que algum campo tem regra. */
function visibilityOf(
  field: JsonObject,
): Pick<FieldRecord, 'key' | 'visibleWhen'> {
  const key = textOf(field.key).trim();
  const visibleWhen = ruleOf(field);
  return {
    ...(key === '' ? {} : { key }),
    ...(visibleWhen === '' ? {} : { visibleWhen }),
  };
}

function drawnFieldsOf(owner: JsonObject): readonly JsonObject[] {
  return Array.isArray(owner.fields) ? owner.fields : [];
}

function optionsOf(field: JsonObject): string[] {
  return Array.isArray(field.options) ? field.options.map(String) : [];
}

interface DrawnField {
  readonly field: JsonObject;
  /** Algum campo do formulário tem regra de exibição. */
  readonly conditional: boolean;
}

function subfieldsOf({
  field,
  conditional,
}: DrawnField): Pick<FieldRecord, 'fields'> {
  if (field.type !== 'group') {
    return {};
  }
  const fields: SubfieldRecord[] = [];
  for (const drawn of drawnFieldsOf(field)) {
    const type = fieldTypeOf(drawn.type);
    fields.push({
      id: textOf(drawn.id),
      label: textOf(drawn.label),
      type,
      required: drawn.required === true,
      ...(type === 'choice' ? { options: optionsOf(drawn) } : {}),
      ...itemTypeOf(drawn),
      ...fileRulesOf(drawn),
      ...checkOf(drawn),
      ...(conditional ? visibilityOf(drawn) : {}),
    });
  }
  return { fields };
}

/** Os campos que o bloco declara, na ordem do desenho. */
export function fieldsOf(node: GraphNode): FieldRecord[] {
  const raw = drawnFieldsOf(node.data);
  const conditional = raw.some((field) => ruleOf(field) !== '');
  const fields: FieldRecord[] = [];
  for (const field of raw) {
    fields.push({
      id: textOf(field.id),
      label: textOf(field.label),
      type: fieldTypeOf(field.type),
      required: field.required === true,
      options: optionsOf(field),
      ...itemTypeOf(field),
      ...fileRulesOf(field),
      ...checkOf(field),
      ...subfieldsOf({ field, conditional }),
      ...(conditional ? visibilityOf(field) : {}),
    });
  }
  return fields;
}

/** Quantos itens o "para cada" deixa abertos ao mesmo tempo, pelo bloco do desenho; fora de 1 a 100, um por vez. */
export function maxConcurrencyOf(params: StepFormParams): number {
  const value = nodeAt(params).node.data.maxConcurrency;
  const valid =
    typeof value === 'number' &&
    Number.isInteger(value) &&
    value >= MIN_CONCURRENCY &&
    value <= MAX_CONCURRENCY;
  return valid ? value : MIN_CONCURRENCY;
}

/** O nome da etapa no bloco do desenho, de qualquer tipo, como o `run` o devolve na etapa em curso. */
export function stepNameOf(params: StepFormParams): string {
  return textOf(nodeAt(params).node.data.label);
}

/** O evento que a espera por evento aguarda, pelo bloco do desenho; `undefined` quando o bloco não o define. */
export function eventNameOf(params: StepFormParams): string | undefined {
  const value = textOf(nodeAt(params).node.data.eventName).trim();
  return value === '' ? undefined : value;
}

/**
 * O formulário da tarefa tirado do bloco do desenho, como o `run` o manda ao `task`: o nome, o tipo, se a pessoa
 * conclui ou escolhe o caminho (aprovação, decisão e decisão inclusiva), os caminhos, as bordas que ela aciona e os
 * campos a preencher.
 */
export function stepFormOf({ document, step }: StepFormParams): StepFormRecord {
  const at = nodeAt({ document, step });
  const { node } = at;
  if (!TASK_NODE_KINDS.has(node.type)) {
    throw new Error(`A etapa ${step} (${node.type}) não espera uma pessoa.`);
  }
  const chosen = CHOSEN_KINDS.has(node.type);
  return {
    stepName: textOf(node.data.label),
    nodeKind: node.type,
    resolution: chosen ? 'choose' : 'complete',
    choices: chosen ? choicesOf(node) : [],
    exceptions: raisableOf(at),
    fields: fieldsOf(node),
  };
}
