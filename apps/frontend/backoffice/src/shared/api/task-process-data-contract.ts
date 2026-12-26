import {
  type DataRow,
  FIELD_TYPES,
  type FieldType,
  type ResultItem,
  type StepValue,
  SUBFIELD_TYPES,
  type SubfieldType,
} from '@/shared/process/fields';
import {
  LIST_ITEM_TYPES,
  type ListItemType,
} from '@/shared/process/item-values';
import {
  isCount,
  isDataItem,
  isFilledText,
  isRecord,
  keepValid,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

/** Um subcampo do grupo, na ordem do desenho. */
export interface ProcessDataSubfield {
  readonly id: string;
  readonly label: string;
  readonly type: SubfieldType;
}

/** Um dado que uma etapa anterior deixou, com o rótulo e o tipo do campo que o recolheu. */
export interface ProcessDataField {
  readonly id: string;
  readonly label: string;
  readonly type: FieldType;
  /** Tipo dos itens; só o tipo `list` tem. */
  readonly itemType?: ListItemType;
  /** Os subcampos; só o tipo `group` tem. */
  readonly fields?: readonly ProcessDataSubfield[];
  /**
   * O valor como o `task` o devolve: a linha do grupo vem pelo id do subcampo, o arquivo, só pelo nome, e o resultado
   * do "para cada", como uma lista com `null` no item sem valor.
   */
  readonly value: StepValue;
}

/** O que uma etapa anterior deixou, com o endereço e o nome dela. */
export interface ProcessDataStep {
  readonly step: string;
  readonly name: string;
  readonly fields: readonly ProcessDataField[];
}

/** Os dados do processo no instante em que a tarefa abriu, só para leitura. */
export interface TaskProcessData {
  /** As entradas do subprocesso em que a etapa está; vazia fora de um. */
  readonly inputs: readonly ProcessDataField[];
  /** As etapas anteriores, na ordem em que deixaram dados. */
  readonly steps: readonly ProcessDataStep[];
  /** Quantos campos ficaram de fora porque os dados passaram do limite. */
  readonly omittedFields: number;
}

function toSubfield(value: unknown): ProcessDataSubfield | null {
  if (!isRecord(value)) {
    return null;
  }
  const { id, label, type } = value;
  if (!isFilledText(id)) {
    return null;
  }
  return {
    id,
    label: isFilledText(label) ? label : id,
    type: knownOption({ value: type, options: SUBFIELD_TYPES }) ?? 'text',
  };
}

/** Lê uma linha do grupo sem as células vazias; `null` na linha sem nenhum valor. */
function toRow(value: unknown): DataRow | null {
  if (!isRecord(value)) {
    return null;
  }
  const row: Record<string, DataRow[string]> = {};
  for (const [id, cell] of Object.entries(value)) {
    if (isDataItem(cell) || typeof cell === 'boolean') {
      row[id] = cell;
    }
  }
  return Object.keys(row).length === 0 ? null : row;
}

function isPlainValue(value: unknown): value is string | number | boolean {
  return isDataItem(value) || typeof value === 'boolean';
}

function toResultItem(value: unknown): ResultItem {
  return isPlainValue(value) ? value : null;
}

/** Lê o valor pelo formato do tipo; `null` quando ele não é um valor que a tela saiba mostrar. */
function toValue(field: UnknownRecord): StepValue | null {
  const { type, value } = field;
  if (isPlainValue(value)) {
    return value;
  }
  if (!Array.isArray(value)) {
    return null;
  }
  if (type === 'group') {
    return keepValid({ value, parse: toRow }) ?? [];
  }
  return value.map(toResultItem);
}

/** Lê um dado; `null` sem id ou sem um valor legível. O tipo que a tela não conhece é lido como texto. */
function toDataField(field: unknown): ProcessDataField | null {
  if (!isRecord(field)) {
    return null;
  }
  const { id, label, type, itemType, fields } = field;
  const value = toValue(field);
  if (!isFilledText(id) || value === null) {
    return null;
  }
  return {
    id,
    label: isFilledText(label) ? label : id,
    type: knownOption({ value: type, options: FIELD_TYPES }) ?? 'text',
    itemType: knownOption({ value: itemType, options: LIST_ITEM_TYPES }),
    fields: keepValid({ value: fields, parse: toSubfield }),
    value,
  };
}

function toDataFields(value: unknown): readonly ProcessDataField[] {
  return keepValid({ value, parse: toDataField }) ?? [];
}

function toDataStep(value: unknown): ProcessDataStep | null {
  if (!isRecord(value)) {
    return null;
  }
  const { step, name, fields } = value;
  if (!isFilledText(step)) {
    return null;
  }
  return {
    step,
    name: isFilledText(name) ? name : step,
    fields: toDataFields(fields),
  };
}

/**
 * Lê os dados do processo do detalhe da tarefa; `undefined` na tarefa sem eles.
 *
 * WHY: eles só ajudam a decidir. Um dado fora do formato fica de fora em vez de derrubar a leitura da tarefa.
 */
export function toTaskProcessData(value: unknown): TaskProcessData | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  const { inputs, steps, omittedFields } = value;
  return {
    inputs: toDataFields(inputs),
    steps: keepValid({ value: steps, parse: toDataStep }) ?? [],
    omittedFields: isCount(omittedFields) ? omittedFields : 0,
  };
}
