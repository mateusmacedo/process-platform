import { isDataKey } from './data-keys';
import {
  type DataItem,
  LIST_ITEM_TYPES,
  type ListItemType,
  readItem,
  readListLines,
} from './item-values';
import {
  isFilledText,
  isRecord,
  keepValid,
  knownOption,
  optionalText,
} from './stored-values';

/**
 * Valor que um campo guarda: texto (a data vai como `AAAA-MM-DD`), número, caixa marcada ou, no campo de lista, os
 * itens na ordem da tela.
 */
export type DataValue = string | number | boolean | readonly DataItem[];

/** Uma posição do resultado do "para cada": o valor do campo naquele item, ou `null` no item que ficou sem ele. */
export type ResultItem = DataItem | boolean | null;

/** O que uma etapa deixou num dado: o valor de um campo ou, no "para cada", a lista dos valores do campo em cada item. */
export type StepValue = DataValue | readonly ResultItem[];

/**
 * Valores pela chave. O que não tem valor fica ausente, nunca `null`; só a posição de um item do "para cada" pode ser
 * `null`, para as posições continuarem alinhadas com a lista de origem (ADR 0041).
 */
export type StepValues = Readonly<Record<string, StepValue>>;

/** Valores de um formulário pela chave do campo: o que a pessoa preenche nunca tem a posição vazia do "para cada". */
export type DataValues = Readonly<Record<string, DataValue>>;

export type FieldType =
  | 'text'
  | 'long-text'
  | 'number'
  | 'date'
  | 'choice'
  | 'checkbox'
  | 'list';

/** Tipos de campo que o painel conhece. */
export const FIELD_TYPES: readonly FieldType[] = [
  'text',
  'long-text',
  'number',
  'date',
  'choice',
  'checkbox',
  'list',
];

/** Campo que a pessoa preenche ao resolver uma etapa. */
export interface StepField {
  readonly id: string;
  readonly label: string;
  readonly type: FieldType;
  readonly required: boolean;
  /** Opções da lista; só o tipo `choice` tem. */
  readonly options?: readonly string[];
  /** Tipo dos itens; só o tipo `list` tem. */
  readonly itemType?: ListItemType;
  /** Nome do campo nas expressões (`etapas.<etapa>.<chave>`); sem ele, vale o id. */
  readonly key?: string;
  /** Expressão que calcula o valor com que o campo começa; a pessoa pode alterar. */
  readonly initial?: string;
}

/** Nome do campo nas expressões e nos dados da execução. */
export function fieldKey(field: StepField): string {
  return field.key ?? field.id;
}

/** O que a pessoa preencheu num campo: o texto digitado, a marca da caixa ou as linhas da lista. */
export type FieldInputValue = string | boolean | readonly string[];

/** Valores preenchidos, pelo id do campo. */
export type FieldValues = Readonly<Record<string, FieldInputValue>>;

/** Valor aceito, como fica no histórico: o rótulo do campo e o texto pronto para leitura. */
export interface FieldEntry {
  readonly label: string;
  readonly value: string;
}

export interface ValidateValuesParams {
  readonly fields?: readonly StepField[];
  readonly values?: FieldValues;
}

export interface AcceptedValues {
  readonly ok: true;
  /** Só os campos preenchidos, na ordem dos campos da etapa. */
  readonly entries: readonly FieldEntry[];
  /** Os mesmos valores com o tipo do campo, pela chave dele: é o que as etapas seguintes leem. */
  readonly data: DataValues;
}

export interface RefusedValues {
  readonly ok: false;
  /** Rótulos dos campos obrigatórios sem valor. */
  readonly missing: readonly string[];
  /** Rótulos dos campos preenchidos com um valor que o tipo não aceita. */
  readonly invalid: readonly string[];
}

export type ValuesCheck = AcceptedValues | RefusedValues;

/** Texto da caixa marcada no histórico. */
const CHECKED_TEXT = 'Sim';
/** Texto da caixa desmarcada no histórico. */
const UNCHECKED_TEXT = 'Não';

/** Leitura de um valor: vazio, recusado pelo tipo do campo ou aceito, já com o texto do histórico. */
interface Reading {
  readonly state: 'empty' | 'invalid' | 'filled';
  readonly text: string;
  /** Valor com o tipo do campo; só o aceito tem. */
  readonly data?: DataValue;
}

const EMPTY: Reading = { state: 'empty', text: '' };
const INVALID: Reading = { state: 'invalid', text: '' };

interface FilledParams {
  /** Texto do histórico. */
  readonly text: string;
  readonly data: DataValue;
}

function filled(params: FilledParams): Reading {
  return { state: 'filled', text: params.text, data: params.data };
}

interface FieldValue {
  readonly field: StepField;
  readonly value: FieldInputValue | undefined;
}

// NOTE: a caixa obrigatória só vale marcada; desmarcada, conta como sem valor.
function readCheckbox(params: FieldValue): Reading {
  const { field, value } = params;
  if (value === undefined) {
    return EMPTY;
  }
  if (typeof value !== 'boolean') {
    return INVALID;
  }
  if (value) {
    return filled({ text: CHECKED_TEXT, data: true });
  }
  return field.required ? EMPTY : filled({ text: UNCHECKED_TEXT, data: false });
}

interface FieldText {
  readonly field: StepField;
  readonly text: string;
}

function readText(params: FieldText): Reading {
  const { field, text } = params;
  if (field.type === 'choice') {
    const options = field.options ?? [];
    const listed = options.some((option) => option.trim() === text);
    return listed ? filled({ text, data: text }) : INVALID;
  }
  const type =
    field.type === 'number' || field.type === 'date' ? field.type : 'text';
  const item = readItem({ type, text });
  return item === undefined ? INVALID : filled(item);
}

/** As linhas da lista; o texto avulso vale como uma linha só, e o que não é texto fica de fora. */
function linesOf(value: FieldInputValue): readonly string[] | null {
  if (typeof value === 'string') {
    return [value];
  }
  if (typeof value === 'boolean') {
    return null;
  }
  return value;
}

function readList(params: FieldValue): Reading {
  const { field, value } = params;
  if (value === undefined) {
    return EMPTY;
  }
  const lines = linesOf(value);
  if (lines === null || field.itemType === undefined) {
    return INVALID;
  }
  const reading = readListLines({ itemType: field.itemType, lines });
  if (reading.state === 'filled') {
    return filled({ text: reading.text, data: reading.data });
  }
  return reading.state === 'empty' ? EMPTY : INVALID;
}

function readValue(params: FieldValue): Reading {
  const { field, value } = params;
  if (field.type === 'checkbox') {
    return readCheckbox(params);
  }
  if (field.type === 'list') {
    return readList(params);
  }
  if (value === undefined) {
    return EMPTY;
  }
  if (typeof value !== 'string') {
    return INVALID;
  }
  const text = value.trim();
  return text === '' ? EMPTY : readText({ field, text });
}

/**
 * Confere os valores preenchidos contra os campos da etapa. Aceita quando todo obrigatório tem valor e nenhum valor
 * foge do tipo: número finito, data `AAAA-MM-DD` do calendário, opção da lista, caixa marcada quando obrigatória e,
 * na lista de valores, até 100 itens do tipo dela (a linha em branco não vai). Valor de campo que a etapa não tem é
 * ignorado.
 *
 * WHY: `hasOwn` evita ler `constructor` e afins do protótipo quando o id do campo coincide com eles.
 */
export function validateValues(params: ValidateValuesParams): ValuesCheck {
  const { fields = [], values = {} } = params;
  const entries: FieldEntry[] = [];
  const data: Record<string, DataValue> = {};
  const missing: string[] = [];
  const invalid: string[] = [];
  for (const field of fields) {
    const value = Object.hasOwn(values, field.id)
      ? values[field.id]
      : undefined;
    const reading = readValue({ field, value });
    if (reading.state === 'filled') {
      entries.push({ label: field.label, value: reading.text });
      if (reading.data !== undefined) {
        data[fieldKey(field)] = reading.data;
      }
    } else if (reading.state === 'invalid') {
      invalid.push(field.label);
    } else if (field.required) {
      missing.push(field.label);
    }
  }
  if (missing.length > 0 || invalid.length > 0) {
    return { ok: false, missing, invalid };
  }
  return { ok: true, entries, data };
}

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
