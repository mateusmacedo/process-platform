import { isDataKey } from './data-keys';
import { toFieldCheck } from './field-check';
import {
  FIELD_TYPES,
  type FieldEntry,
  fieldKey,
  type StepField,
  SUBFIELD_TYPES,
} from './fields';
import type { FileRules } from './file-reference';
import { FILE_TYPES, MAX_FILE_BYTES } from './file-types';
import { LIST_ITEM_TYPES } from './item-values';
import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  keepValid,
  knownOption,
  optionalText,
  type UnknownRecord,
} from './stored-values';

function toOptions(value: unknown): string[] | undefined {
  const options = keepValid({
    value,
    parse: (item) => (isFilledText(item) ? item.trim() : null),
  });
  return options ? [...new Set(options)] : undefined;
}

// WHY: sem tipo conhecido ou com tamanho fora do limite o `task` não aceita arquivo, e o campo fica fora do contrato.
export function toFileRules(value: unknown): FileRules | undefined {
  if (!isRecord(value) || !Array.isArray(value.types)) {
    return undefined;
  }
  const types = FILE_TYPES.filter((type) =>
    (value.types as readonly unknown[]).includes(type),
  );
  const { maxBytes } = value;
  if (types.length === 0 || !isFileSize(maxBytes)) {
    return undefined;
  }
  return { types, maxBytes };
}

function isFileSize(value: unknown): value is number {
  return isPositiveInteger(value) && value <= MAX_FILE_BYTES;
}

function toField(value: unknown): StepField | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.id) ||
    !isFilledText(value.label)
  ) {
    return null;
  }
  const type = knownOption({ value: value.type, options: FIELD_TYPES });
  if (type === undefined) {
    return null;
  }
  const field: StepField = {
    id: value.id,
    label: value.label.trim(),
    type,
    required: value.required === true,
    key: isDataKey(value.key) ? value.key : undefined,
    initial: optionalText(value.initial)?.trim(),
    visibleWhen: optionalText(value.visibleWhen)?.trim(),
  };
  return withTypeRules({ field, stored: value });
}

interface TypeRulesParams {
  readonly field: StepField;
  readonly stored: UnknownRecord;
}

/**
 * O campo com o que só o tipo dele tem; sem o que o tipo exige, o campo sai.
 *
 * WHY: lista sem opção nunca recebe valor, e obrigatória travaria a etapa para sempre; a lista de valores sem o tipo
 * dos itens sai, como o `run` a descarta, e o grupo sem subcampo legível não tem o que preencher.
 */
function withTypeRules({ field, stored }: TypeRulesParams): StepField | null {
  switch (field.type) {
    case 'file': {
      const file = toFileRules(stored.file);
      return file ? { ...field, initial: undefined, file } : null;
    }
    case 'group': {
      const fields = toSubfields(stored.fields);
      return fields ? { ...field, initial: undefined, fields } : null;
    }
    case 'list': {
      const itemType = knownOption({
        value: stored.itemType,
        options: LIST_ITEM_TYPES,
      });
      return itemType ? { ...field, itemType } : null;
    }
    case 'choice': {
      const options = toOptions(stored.options);
      return options ? { ...field, options } : null;
    }
    case 'text': {
      const check = toFieldCheck(stored.check);
      return check ? { ...field, check } : field;
    }
    default:
      return field;
  }
}

// NOTE: o subcampo não tem valor inicial, regra de exibição nem conferência, e o grupo tem um nível só (ADR 0041).
function toSubfield(value: unknown): StepField | null {
  if (
    !isRecord(value) ||
    knownOption({ value: value.type, options: SUBFIELD_TYPES }) === undefined
  ) {
    return null;
  }
  const field = toField(value);
  return (
    field && {
      ...field,
      initial: undefined,
      visibleWhen: undefined,
      check: undefined,
    }
  );
}

function toSubfields(value: unknown): StepField[] | undefined {
  const fields = keepValid({ value, parse: toSubfield });
  return fields && withoutRepeated(fields);
}

/** Tira o id repetido (fica o primeiro) e a chave repetida, que passa a valer pelo id. */
function withoutRepeated(fields: readonly StepField[]): StepField[] {
  const ids = new Set<string>();
  const keys = new Set<string>();
  const unique: StepField[] = [];
  for (const field of fields) {
    if (ids.has(field.id)) {
      continue;
    }
    ids.add(field.id);
    const repeated = field.key !== undefined && keys.has(field.key);
    const kept: StepField = repeated ? { ...field, key: undefined } : field;
    keys.add(fieldKey(kept));
    unique.push(kept);
  }
  return unique;
}

/**
 * Campos de uma etapa lidos do armazenamento. O campo ilegível, a lista sem opção, a lista de valores sem o tipo dos
 * itens e o id repetido (fica o primeiro) saem, sem derrubar os outros; `undefined` quando não sobra nenhum. A chave
 * repetida sai do segundo campo, que passa a valer pelo id: dois campos com o mesmo nome gravariam um por cima do outro
 * nos dados da execução.
 */
export function parseFields(value: unknown): StepField[] | undefined {
  const fields = keepValid({ value, parse: toField });
  return fields && withoutRepeated(fields);
}

function toEntry(value: unknown): FieldEntry | null {
  return isRecord(value) &&
    typeof value.label === 'string' &&
    typeof value.value === 'string'
    ? { label: value.label, value: value.value }
    : null;
}

/** Valores do histórico lidos do armazenamento; `undefined` quando não há nenhum legível. */
export function parseEntries(value: unknown): FieldEntry[] | undefined {
  return keepValid({ value, parse: toEntry });
}
