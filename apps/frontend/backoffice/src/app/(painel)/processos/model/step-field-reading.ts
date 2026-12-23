import { toDraftCheck } from '@/shared/process/field-check';
import {
  FIELD_TYPES,
  type FieldType,
  type StepField,
} from '@/shared/process/fields';
import type { FileRules } from '@/shared/process/file-reference';
import { FILE_TYPES, MAX_FILE_BYTES } from '@/shared/process/file-types';
import { LIST_ITEM_TYPES } from '@/shared/process/item-values';
import {
  isFilledText,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import { asSubfield, withoutInitial } from './group-fields';

/** Chave, valor inicial e regra de exibição como estão no rascunho, mesmo ainda errados: é a validação que os aponta. */
function optionalData(
  value: UnknownRecord,
): Pick<StepField, 'key' | 'initial' | 'visibleWhen'> {
  const data: { key?: string; initial?: string; visibleWhen?: string } = {};
  if (typeof value.key === 'string' && value.key !== '') {
    data.key = value.key;
  }
  if (typeof value.initial === 'string' && value.initial !== '') {
    data.initial = value.initial;
  }
  if (typeof value.visibleWhen === 'string' && value.visibleWhen.trim()) {
    data.visibleWhen = value.visibleWhen;
  }
  return data;
}

function textsOf(value: unknown): string[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter((item) => typeof item === 'string');
}

function readSubfields(value: unknown): StepField[] {
  return Array.isArray(value) ? readStepFields(value).map(asSubfield) : [];
}

// NOTE: o rascunho guarda as regras pela metade, e é a validação que aponta o que falta.
function readFileRules(value: unknown): FileRules {
  const rules = isRecord(value) ? value : {};
  const written = textsOf(rules.types);
  const { maxBytes } = rules;
  return {
    types: FILE_TYPES.filter((type) => written.includes(type)),
    maxBytes: typeof maxBytes === 'number' ? maxBytes : MAX_FILE_BYTES,
  };
}

interface TypeDataParams {
  readonly type: FieldType;
  /** O campo como está no rascunho. */
  readonly value: UnknownRecord;
}

/** O que só um tipo de campo tem: as opções, os subcampos do grupo e o tipo dos itens da lista, quando conhecido. */
function typeData({ type, value }: TypeDataParams): Partial<StepField> {
  if (type === 'choice') {
    return { options: textsOf(value.options) };
  }
  if (type === 'group') {
    return { fields: readSubfields(value.fields) };
  }
  if (type === 'file') {
    return { file: readFileRules(value.file) };
  }
  if (type === 'text') {
    const check = toDraftCheck(value.check);
    return check ? { check } : {};
  }
  if (type !== 'list') {
    return {};
  }
  const itemType = knownOption({
    value: value.itemType,
    options: LIST_ITEM_TYPES,
  });
  return itemType === undefined ? {} : { itemType };
}

/**
 * Campo lido de um rascunho. Aceita o campo ainda incompleto (sem nome, lista sem opções, lista de valores sem o tipo
 * dos itens), porque o rascunho guarda o trabalho pela metade e é a validação que aponta o que falta; só sai o que não
 * dá para editar: sem id ou de tipo desconhecido.
 */
function toStepField(value: unknown): StepField | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const type = knownOption({ value: value.type, options: FIELD_TYPES });
  if (typeof value.label !== 'string' || type === undefined) {
    return null;
  }
  const field: StepField = {
    id: value.id,
    label: value.label,
    type,
    required: value.required === true,
    ...optionalData(value),
    ...typeData({ type, value }),
  };
  return type === 'group' || type === 'file' ? withoutInitial(field) : field;
}

/** Campos legíveis de uma lista salva, sem id repetido (fica o primeiro). */
export function readStepFields(items: readonly unknown[]): StepField[] {
  const ids = new Set<string>();
  const fields: StepField[] = [];
  for (const item of items) {
    const field = toStepField(item);
    if (field !== null && !ids.has(field.id)) {
      ids.add(field.id);
      fields.push(field);
    }
  }
  return fields;
}
