import {
  type DataValue,
  type FieldEntry,
  type FieldInputValue,
  fieldKey,
  type StepField,
  type ValidateValuesParams,
  type ValuesCheck,
} from './fields';
import { readItem, readListLines } from './item-values';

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

export interface FieldValue {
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
 * A resposta de um campo visível como a regra de exibição a lê: `undefined` sem valor ou com valor que o tipo não
 * aceita. A caixa sem toque ou desmarcada responde `false`, mesmo obrigatória.
 */
export function readAnswer(params: FieldValue): DataValue | undefined {
  const { field, value } = params;
  if (field.type === 'checkbox') {
    return value === undefined || value === false
      ? false
      : readValue(params).data;
  }
  return readValue(params).data;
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
  const { fields = [], values = {}, keyOf = fieldKey } = params;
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
        data[keyOf(field)] = reading.data;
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
