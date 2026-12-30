import type { DataValue, FieldInputValue, StepField } from './fields';
import { acceptsFile, isFileReference } from './file-reference';
import { readItem } from './item-values';

/** Texto da caixa marcada no histórico. */
const CHECKED_TEXT = 'Sim';
/** Texto da caixa desmarcada no histórico. */
const UNCHECKED_TEXT = 'Não';

/** O que falta ou está errado numa célula de um grupo. */
export interface RowProblem {
  /** Posição da linha na tela, a partir de 0. */
  readonly row: number;
  readonly fieldId: string;
  /** `hidden-only`: a linha só tem valor em campo que a regra esconde; vale a linha, sem campo. */
  readonly kind: 'missing' | 'invalid' | 'too-long' | 'hidden-only';
  /** Como a recusa a nomeia: `Sócios, linha 2: Documento`. */
  readonly label: string;
}

/** Leitura de um valor: vazio, recusado pelo tipo do campo ou aceito, já com o texto do histórico. */
export interface Reading {
  readonly state: 'empty' | 'invalid' | 'filled';
  readonly text: string;
  /**
   * Valor com o tipo do campo, como a regra de exibição o lê; o aceito tem, e também o grupo em que só falta um
   * obrigatório.
   */
  readonly data?: DataValue;
  /** As células recusadas de um grupo. */
  readonly problems?: readonly RowProblem[];
}

export const EMPTY: Reading = { state: 'empty', text: '' };
export const INVALID: Reading = { state: 'invalid', text: '' };

export interface FieldValue {
  readonly field: StepField;
  readonly value: FieldInputValue | undefined;
  /** Nome de cada subcampo nas linhas de um grupo; o padrão é a chave. */
  readonly keyOf?: (field: StepField) => string;
}

export interface FilledParams {
  /** Texto do histórico. */
  readonly text: string;
  readonly data: DataValue;
}

export function filled(params: FilledParams): Reading {
  return { state: 'filled', text: params.text, data: params.data };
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

// NOTE: o texto vazio é o arquivo tirado ou ainda não enviado.
export function readFile(params: FieldValue): Reading {
  const { field, value } = params;
  if (value === undefined || value === '') {
    return EMPTY;
  }
  if (!isFileReference(value) || field.file === undefined) {
    return INVALID;
  }
  return acceptsFile({ rules: field.file, file: value })
    ? filled({ text: value.name, data: value })
    : INVALID;
}

/** Lê o valor de um campo simples: caixa, texto, texto longo, número, data ou opção. */
export function readScalar(params: FieldValue): Reading {
  const { field, value } = params;
  if (field.type === 'checkbox') {
    return readCheckbox(params);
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
