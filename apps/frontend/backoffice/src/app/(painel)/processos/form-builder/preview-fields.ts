import { fieldKeys, stepFieldName } from '@/shared/process/field-keys';
import { parseFields } from '@/shared/process/field-parsing';
import type { StepField } from '@/shared/process/fields';

import type { BlockKind } from '../model/blocks';

export interface PreviewFieldsParams {
  readonly fields: readonly StepField[];
  readonly kind: BlockKind;
}

export interface PreviewFields {
  /** Os campos que a tarefa mostra, com o nome e as opções já limpos. */
  readonly shown: readonly StepField[];
  /** Nomes dos campos que a tarefa deixa de fora: falta algo neles, ou o bloco não aceita o tipo. */
  readonly omitted: readonly string[];
  /** Nomes dos campos que começam com um valor calculado. */
  readonly calculated: readonly string[];
}

/**
 * O que a tarefa mostraria com os campos do bloco. Quem monta a tarefa tira o campo sem nome, a lista de opções vazia,
 * a lista de valores sem o tipo dos itens e, no "para cada", a lista de valores; a prévia segue a mesma regra. Cada
 * campo leva a chave escrita ou a sugerida, com que a regra de exibição o cita.
 */
export function previewFields({
  fields,
  kind,
}: PreviewFieldsParams): PreviewFields {
  const readable = parseFields(fields) ?? [];
  const keys = fieldKeys(fields);
  const shown = readable
    .filter((field) => kind !== 'for-each' || field.type !== 'list')
    .map((field) => ({ ...field, key: keys.get(field.id) }));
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
