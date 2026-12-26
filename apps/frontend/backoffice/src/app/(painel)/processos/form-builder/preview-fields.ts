import {
  fieldKeys,
  stepFieldName,
  subfieldKeys,
} from '@/shared/process/field-keys';
import { parseFields } from '@/shared/process/field-parsing';
import type { StepField } from '@/shared/process/fields';

import type { BlockKind } from '../model/blocks';
import { returnsResults } from '../model/script-blocks';
import { fieldTypeOptions } from '../model/step-fields';

export interface PreviewFieldsParams {
  readonly fields: readonly StepField[];
  readonly kind: BlockKind;
  /** A etapa abre uma tarefa por instância. */
  readonly repeated?: boolean;
}

export interface PreviewFields {
  /** Os campos que a tarefa mostra, com o nome e as opções já limpos. */
  readonly shown: readonly StepField[];
  /** Nomes dos campos que a tarefa deixa de fora: falta algo neles, ou o bloco não aceita o tipo. */
  readonly omitted: readonly string[];
  /** Nomes dos campos que começam com um valor calculado. */
  readonly calculated: readonly string[];
}

interface WithSubfieldKeysParams {
  /** O campo como a tarefa o mostra. */
  readonly field: StepField;
  /** O mesmo campo como está no bloco, de onde as chaves saem. */
  readonly written: StepField | undefined;
}

/** Os subcampos do grupo com a chave escrita ou a sugerida, com que as expressões os leem. */
function withSubfieldKeys({
  field,
  written,
}: WithSubfieldKeysParams): StepField {
  if (field.fields === undefined) {
    return field;
  }
  const keys = subfieldKeys(written?.fields ?? []);
  const fields = field.fields.map((subfield) => ({
    ...subfield,
    key: keys.get(subfield.id),
  }));
  return { ...field, fields };
}

interface RequiredParams {
  readonly field: StepField;
  readonly kind: BlockKind;
}

/** O resultado de um script é sempre obrigatório; a caixa de marcação vale também desmarcada. */
function isRequired({ field, kind }: RequiredParams): boolean {
  return returnsResults(kind) ? field.type !== 'checkbox' : field.required;
}

/**
 * O que a tarefa mostraria com os campos do bloco. Quem monta a tarefa tira o campo sem nome, a lista de opções vazia,
 * a lista de valores sem o tipo dos itens, o grupo sem subcampo legível e, no "para cada" e na etapa que se repete, a
 * lista e o grupo; a prévia segue a mesma regra. Cada campo leva a chave escrita ou a sugerida, com que a regra de
 * exibição o cita.
 */
export function previewFields({
  fields,
  kind,
  repeated,
}: PreviewFieldsParams): PreviewFields {
  const readable = parseFields(fields) ?? [];
  const keys = fieldKeys(fields);
  const options = fieldTypeOptions({ kind, repeated, current: 'text' });
  const offered = new Set(options.map(({ value }) => value));
  const written = new Map(fields.map((field) => [field.id, field]));
  const shown = readable
    .filter((field) => offered.has(field.type))
    .map((field) => ({
      ...withSubfieldKeys({ field, written: written.get(field.id) }),
      key: keys.get(field.id),
      required: isRequired({ field, kind }),
    }));
  const shownIds = new Set(shown.map((field) => field.id));
  const omitted: string[] = [];
  for (const [index, field] of fields.entries()) {
    if (!shownIds.has(field.id)) {
      omitted.push(stepFieldName({ field, position: index + 1 }));
    }
  }
  const calculated = shown
    .filter((field) => field.initial !== undefined)
    .map((field) => field.label);
  return { shown, omitted, calculated };
}
