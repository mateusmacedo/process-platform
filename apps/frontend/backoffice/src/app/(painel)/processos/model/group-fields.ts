import { FIELD_PREFIX, stepFieldName } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';

import { suggestedName } from './names';
import {
  GROUP_SCOPE,
  lastingKeys,
  withKeptKeys,
  withRenamedField,
} from './step-field-keys';

/** O que dá para mudar num subcampo (ADR 0041). */
export type SubfieldPatch = Partial<
  Pick<StepField, 'label' | 'type' | 'required' | 'options' | 'key'>
>;

/**
 * O subcampo só com o que ele pode ter: sem valor inicial, regra de exibição, tipo dos itens ou subcampos. Só a lista
 * de opções tem opções, e a chave apagada sai, em vez de ficar como texto vazio.
 */
export function asSubfield(field: StepField): StepField {
  const { id, label, type, required, key, options } = field;
  let subfield: StepField = { id, label, type, required };
  if (key) {
    subfield = { ...subfield, key };
  }
  return type === 'choice' ? { ...subfield, options: options ?? [] } : subfield;
}

/** O grupo não começa com um valor calculado (ADR 0041). */
export function withoutInitial({ initial, ...field }: StepField): StepField {
  return field;
}

export interface SubfieldsParams {
  readonly fields: readonly StepField[];
  readonly id: string;
}

/** Os subcampos com um texto curto no fim, com um nome provisório que nenhum outro mostra. */
export function addSubfield({
  fields,
  id,
}: SubfieldsParams): readonly StepField[] {
  const taken = fields.map((field, index) =>
    stepFieldName({ field, position: index + 1 }),
  );
  const label = suggestedName({ prefix: FIELD_PREFIX, taken });
  return [...fields, { id, label, type: 'text', required: false }];
}

export interface PatchSubfieldParams extends SubfieldsParams {
  readonly patch: SubfieldPatch;
}

/** Os subcampos com um deles alterado; o nome novo não muda a chave dos outros. */
export function patchSubfield({
  fields,
  id,
  patch,
}: PatchSubfieldParams): readonly StepField[] {
  const after = fields.map((field) =>
    field.id === id ? asSubfield({ ...field, ...patch }) : field,
  );
  return patch.label === undefined
    ? after
    : withRenamedField({
        before: fields,
        after,
        fieldId: id,
        scope: GROUP_SCOPE,
      });
}

export interface MoveSubfieldParams extends SubfieldsParams {
  /** Posição do subcampo depois do movimento, a partir de 0. */
  readonly toIndex: number;
}

export function moveSubfield({
  fields,
  id,
  toIndex,
}: MoveSubfieldParams): readonly StepField[] {
  const field = fields.find((candidate) => candidate.id === id);
  if (field === undefined) {
    return fields;
  }
  const others = fields.filter((candidate) => candidate.id !== id);
  const after = [...others.slice(0, toIndex), field, ...others.slice(toIndex)];
  return keepingKeys({ before: fields, after });
}

export function removeSubfield({
  fields,
  id,
}: SubfieldsParams): readonly StepField[] {
  const after = fields.filter((field) => field.id !== id);
  return keepingKeys({ before: fields, after });
}

interface KeepingKeysParams {
  readonly before: readonly StepField[];
  readonly after: readonly StepField[];
}

function keepingKeys({
  before,
  after,
}: KeepingKeysParams): readonly StepField[] {
  const previous = lastingKeys(before, GROUP_SCOPE);
  return withKeptKeys({ fields: after, previous, scope: GROUP_SCOPE });
}
