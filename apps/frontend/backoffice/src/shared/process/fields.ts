import type { DataItem, ListItemType } from './item-values';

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
  /** Regra em CEL que diz se o campo aparece, pelas respostas dos anteriores (ADR 0019). */
  readonly visibleWhen?: string;
}

/** Nome do campo nas expressões e nos dados da execução. */
export function fieldKey(field: StepField): string {
  return field.key ?? field.id;
}

// WHY: o `task` e o `run` leem os valores de uma decisão pelo id do campo, e não pela chave.
export function fieldId(field: StepField): string {
  return field.id;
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
