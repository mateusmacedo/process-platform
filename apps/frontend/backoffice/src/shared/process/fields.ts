import type { FieldCheck } from './field-check';
import type { FileReference, FileRules } from './file-reference';
import type { DataItem, ListItemType } from './item-values';

/** O que uma célula de grupo guarda: um valor simples, os itens de uma lista ou a referência de um arquivo. */
export type DataCell = DataItem | boolean | readonly DataItem[] | FileReference;

/** Uma linha de um grupo nos dados: os valores pela chave do subcampo; o subcampo sem valor fica ausente. */
export type DataRow = Readonly<Record<string, DataCell>>;

/**
 * Valor que um campo guarda: texto (a data vai como `AAAA-MM-DD`), número, caixa marcada, os itens de um campo de
 * lista, as linhas de um grupo, na ordem da tela, ou a referência de um arquivo.
 */
export type DataValue =
  | string
  | number
  | boolean
  | readonly DataItem[]
  | readonly DataRow[]
  | FileReference;

/** Uma posição do resultado do "para cada": o valor do campo naquele item, ou `null` no item que ficou sem ele. */
export type ResultItem = DataItem | boolean | FileReference | null;

/** O que não tem nada dentro, num objeto dos dados. */
type PlainMember = DataItem | boolean | null;

/** Um objeto que a carga de um evento ou uma expressão deixou, com listas e outros objetos dentro. */
export interface StructuredObject {
  readonly [name: string]:
    | PlainMember
    | StructuredObject
    | readonly PlainMember[]
    | readonly StructuredObject[];
}

/**
 * O que uma etapa deixou num dado: o valor de um campo; no "para cada", a lista dos valores do campo em cada item; ou,
 * na carga de um evento, o objeto e a lista de objetos.
 */
export type StepValue =
  | DataValue
  | readonly ResultItem[]
  | StructuredObject
  | readonly StructuredObject[];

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
  | 'list'
  | 'group'
  | 'file';

/** Tipos de campo que o painel conhece. */
export const FIELD_TYPES: readonly FieldType[] = [
  'text',
  'long-text',
  'number',
  'date',
  'choice',
  'checkbox',
  'list',
  'group',
  'file',
];

/** Tipos que um subcampo de um grupo aceita (ADR 0041). */
export const SUBFIELD_TYPES = [
  'text',
  'number',
  'date',
  'choice',
  'checkbox',
  'long-text',
  'list',
  'file',
] as const satisfies readonly FieldType[];

export type SubfieldType = (typeof SUBFIELD_TYPES)[number];

/** O máximo de subcampos de um grupo, como o processo aceita (ADR 0041). */
export const MAX_GROUP_FIELDS = 10;

/** O máximo de linhas de um grupo, como o processo aceita (ADR 0041). */
export const MAX_GROUP_ROWS = 50;

/** Quantos caracteres um texto da linha de um grupo aceita (ADR 0041). */
export const MAX_ROW_TEXT = 200;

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
  /** Subcampos que se repetem em cada linha; só o tipo `group` tem, e num nível só (ADR 0041). */
  readonly fields?: readonly StepField[];
  /** O que o campo aceita; só o tipo `file` tem (ADR 0053). */
  readonly file?: FileRules;
  /** Conferência do valor numa API; só o campo `text`, do topo ou de linha de grupo, tem (ADR 0054). */
  readonly check?: FieldCheck;
  /** Nome do campo nas expressões (`etapas.<etapa>.<chave>`); sem ele, vale o id. */
  readonly key?: string;
  /** Expressão que calcula o valor com que o campo começa; a pessoa pode alterar. */
  readonly initial?: string;
  /** Regra em CEL que diz se o campo aparece, pelas respostas dos anteriores (ADR 0019). */
  readonly visibleWhen?: string;
  /** Só no grupo já avaliado: os subcampos que aparecem numa linha com esses valores. */
  readonly rowFields?: (row: GroupRow) => readonly StepField[];
}

/** Nome do campo nas expressões e nos dados da execução. */
export function fieldKey(field: StepField): string {
  return field.key ?? field.id;
}

// WHY: o `task` e o `run` leem os valores de uma decisão pelo id do campo, e não pela chave.
export function fieldId(field: StepField): string {
  return field.id;
}

/** O que a pessoa preencheu numa célula de grupo. */
export type CellInputValue =
  | string
  | boolean
  | readonly string[]
  | FileReference;

/** O que a pessoa preencheu numa linha de um grupo, pelo id do subcampo. */
export type GroupRow = Readonly<Record<string, CellInputValue>>;

/**
 * O que a pessoa preencheu num campo: o texto digitado, a marca da caixa, as linhas da lista, as do grupo ou o arquivo
 * já enviado.
 */
export type FieldInputValue =
  | string
  | boolean
  | readonly string[]
  | readonly GroupRow[]
  | FileReference;

/** O valor preenchido são linhas de texto, como as da lista de valores; a lista vazia também vale. */
export function isTextList(
  value: FieldInputValue | undefined,
): value is readonly string[] {
  return (
    Array.isArray(value) && value.every((line) => typeof line === 'string')
  );
}

/** O valor preenchido são linhas de um grupo; a lista vazia também vale. */
export function isRowList(
  value: FieldInputValue | undefined,
): value is readonly GroupRow[] {
  return Array.isArray(value) && value.every((row) => typeof row === 'object');
}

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
  /** Nome de cada valor em `data`; o padrão é a chave do campo (`key`). */
  readonly keyOf?: (field: StepField) => string;
}

export interface AcceptedValues {
  readonly ok: true;
  /** Só os campos preenchidos, na ordem dos campos da etapa. */
  readonly entries: readonly FieldEntry[];
  /** Os mesmos valores com o tipo do campo, pelo nome que `keyOf` dá. */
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
