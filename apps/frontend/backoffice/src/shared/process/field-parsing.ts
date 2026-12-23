import { isDataKey } from './data-keys';
import {
  FIELD_TYPES,
  type FieldEntry,
  fieldKey,
  type StepField,
} from './fields';
import { LIST_ITEM_TYPES } from './item-values';
import {
  isFilledText,
  isRecord,
  keepValid,
  knownOption,
  optionalText,
} from './stored-values';

function toOptions(value: unknown): string[] | undefined {
  const options = keepValid({
    value,
    parse: (item) => (isFilledText(item) ? item.trim() : null),
  });
  return options ? [...new Set(options)] : undefined;
}

/**
 * WHY: lista sem opção nunca recebe valor, e obrigatória travaria a etapa para sempre; a lista de valores sem o tipo
 * dos itens sai, como o `run` a descarta.
 */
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
  if (type === 'list') {
    const itemType = knownOption({
      value: value.itemType,
      options: LIST_ITEM_TYPES,
    });
    return itemType === undefined ? null : { ...field, itemType };
  }
  if (type !== 'choice') {
    return field;
  }
  const options = toOptions(value.options);
  return options ? { ...field, options } : null;
}

/**
 * Campos de uma etapa lidos do armazenamento. O campo ilegível, a lista sem opção, a lista de valores sem o tipo dos
 * itens e o id repetido (fica o primeiro) saem, sem derrubar os outros; `undefined` quando não sobra nenhum. A chave repetida sai do segundo campo, que
 * passa a valer pelo id: dois campos com o mesmo nome gravariam um por cima do outro nos dados da execução.
 */
export function parseFields(value: unknown): StepField[] | undefined {
  const fields = keepValid({ value, parse: toField });
  if (!fields) {
    return undefined;
  }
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
