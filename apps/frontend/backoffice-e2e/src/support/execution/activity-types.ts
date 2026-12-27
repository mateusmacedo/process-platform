import { activityCatalog } from '../process-service/activity-catalog';
import { operationOutputOf } from './operation-output';
import type { FieldRecord, FieldType, JsonObject } from './records';
import type { StepFormParams } from './step-graph';
import { activityOf, operationRefOf } from './step-settings';

/** O valor de `contract` da atividade cujos campos são os da operação escolhida, e não os do catálogo. */
const GUIDED_BY_OPERATION = 'operation';

/** Uma entrada do catálogo de atividades, só com o que o `run` simulado lê. */
export interface ActivityTypeEntry {
  /** O tipo como o bloco o guarda: `<nome>.v<versão>`. */
  readonly ref: string;
  readonly title: string;
  /** O esquema da saída da atividade (JSON Schema), de onde vêm os campos do resultado. */
  readonly output: JsonObject;
  /** Os campos da atividade são os da operação que o bloco escolhe. */
  readonly guided: boolean;
}

/** A atividade do bloco, já achada no catálogo, e a conexão que ela usa. */
export interface ActivityOfBlock {
  readonly type: ActivityTypeEntry;
  readonly connectionId: string;
}

function objectOf(value: unknown): JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
    ? (value as JsonObject)
    : {};
}

function textOf(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function textsOf(value: unknown): string[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter((item): item is string => typeof item === 'string');
}

function refOf(entry: JsonObject): string {
  return `${textOf(entry.name)}.v${String(entry.version)}`;
}

/** A entrada do catálogo pelo tipo `<nome>.v<versão>`; fora do catálogo, o roteiro do e2e está errado. */
export function activityTypeOf(ref: string): ActivityTypeEntry {
  const entry = activityCatalog().find((candidate) => refOf(candidate) === ref);
  if (entry === undefined) {
    throw new Error(
      `O catálogo de atividades não tem ${ref}: o roteiro do e2e só agenda atividade do catálogo.`,
    );
  }
  return {
    ref,
    title: textOf(entry.title),
    output: objectOf(entry.output),
    guided: entry.contract === GUIDED_BY_OPERATION,
  };
}

/** A atividade do bloco da etapa; o bloco sem atividade e sem conexão não vai ao worker. */
export function activityOfBlock(params: StepFormParams): ActivityOfBlock {
  const block = activityOf(params);
  if (block === null) {
    throw new Error(
      `O bloco ${params.step} não diz a atividade e a conexão: o roteiro do e2e só agenda o bloco que as tem.`,
    );
  }
  const type = activityTypeOf(block.activityType);
  if (!type.guided) {
    return { type, connectionId: block.connectionId };
  }
  const output = operationOutputOf({
    document: params.document,
    operationRef: operationRefOf(params),
  });
  return { type: { ...type, output }, connectionId: block.connectionId };
}

/** O tipo do campo pelo da propriedade, como o `run` lê o esquema: lista fechada, data, número, marca ou texto. */
function fieldTypeOf(property: JsonObject): FieldType {
  if (property.type === 'number') {
    return 'number';
  }
  if (property.type === 'boolean') {
    return 'checkbox';
  }
  if (Array.isArray(property.enum)) {
    return 'choice';
  }
  return property.format === 'date' ? 'date' : 'text';
}

/** Os tipos que não cabem num campo do formulário: o `run` os deixa fora dele. */
const STRUCTURED_TYPES: ReadonlySet<unknown> = new Set(['object', 'array']);

/**
 * Um campo por propriedade simples da saída, na ordem do esquema, como o `run` monta o formulário da etapa da
 * atividade: o id e a chave são o nome da propriedade, o rótulo é o título (ou o nome) e a obrigatoriedade vem da lista
 * `required`.
 */
export function resultFieldsOf(
  type: ActivityTypeEntry,
): readonly FieldRecord[] {
  const properties = objectOf(type.output.properties);
  const required = new Set(textsOf(type.output.required));
  const fields: FieldRecord[] = [];
  for (const [name, value] of Object.entries(properties)) {
    const property = objectOf(value);
    if (STRUCTURED_TYPES.has(property.type)) {
      continue;
    }
    const title = textOf(property.title);
    const fieldType = fieldTypeOf(property);
    fields.push({
      id: name,
      label: title.trim() === '' ? name : title,
      type: fieldType,
      required: required.has(name),
      options: fieldType === 'choice' ? textsOf(property.enum) : [],
    });
  }
  return fields;
}
