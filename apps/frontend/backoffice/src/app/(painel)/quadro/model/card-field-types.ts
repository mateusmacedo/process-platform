/** Valor de um campo do tipo do card: texto (também a data `AAAA-MM-DD` e a opção da lista), número ou sim e não. */
export type CardFieldValue = string | number | boolean;

/** Tipo do valor de um campo; a data e a lista de opções são campos de texto. */
export type CardFieldType = 'string' | 'number' | 'boolean';

/** Campo de um tipo de card, como "Valor" ou "Nota fiscal". */
export interface CardFieldDefinition {
  /** Nome do campo nos valores do card: começa por letra e tem só letras, números e `_`. */
  readonly name: string;
  /** Rótulo na tela. */
  readonly title: string;
  readonly type: CardFieldType;
  /** O texto é uma data `AAAA-MM-DD`. */
  readonly date?: boolean;
  /** Lista de opções; o valor precisa ser uma delas. */
  readonly options?: readonly CardFieldValue[];
  /** Valor inicial que a tela mostra; o serviço não o grava sozinho. */
  readonly defaultValue?: CardFieldValue;
  readonly required: boolean;
}
