/** O que a pessoa digita na carga de um evento e o valor que o serviço recebe dela, no tipo de cada campo. */
import type { PropertyType } from './declarations';
import type { ListItem, StructureField } from './structure-fields';

/** Um item da lista na tela. */
export interface TypedItem {
  /** Identidade do item, que não muda quando outro sai. */
  readonly key: number;
  readonly value?: TypedValue;
}

/** O que a pessoa digitou em cada campo, pelo nome dele. */
export interface TypedPayload {
  readonly [name: string]: TypedValue | undefined;
}

/**
 * O que a pessoa digitou num campo: o texto, a marca da caixa, as linhas de uma lista de texto, número ou data, os
 * itens das outras listas ou os campos de um grupo.
 */
export type TypedValue =
  | string
  | boolean
  | { readonly kind: 'lines'; readonly lines: readonly string[] }
  | { readonly kind: 'items'; readonly items: readonly TypedItem[] }
  | { readonly kind: 'group'; readonly fields: TypedPayload };

/** Os campos digitados de um grupo; nenhum antes de a pessoa mexer nele. */
export function typedFields(value: TypedValue | undefined): TypedPayload {
  return typeof value === 'object' && value.kind === 'group'
    ? value.fields
    : {};
}

/** Os itens de uma lista de grupos, de opções ou de caixas. */
export function typedItems(
  value: TypedValue | undefined,
): readonly TypedItem[] {
  return typeof value === 'object' && value.kind === 'items' ? value.items : [];
}

/** As linhas de uma lista de texto, número ou data. */
export function typedLines(
  value: TypedValue | undefined,
): readonly string[] | undefined {
  return typeof value === 'object' && value.kind === 'lines'
    ? value.lines
    : undefined;
}

export function withNewItem(items: readonly TypedItem[]): readonly TypedItem[] {
  const last = items.at(-1)?.key ?? 0;
  return [...items, { key: last + 1 }];
}

export interface ChangedItemParams {
  readonly items: readonly TypedItem[];
  readonly changed: TypedItem;
}

export function withChangedItem({
  items,
  changed,
}: ChangedItemParams): readonly TypedItem[] {
  return items.map((item) => (item.key === changed.key ? changed : item));
}

export interface PayloadValuesParams {
  readonly fields: readonly StructureField[];
  readonly typed: TypedPayload;
}

interface SimpleValueParams {
  readonly type: PropertyType;
  readonly value: TypedValue | undefined;
}

function simpleValue({
  type,
  value,
}: SimpleValueParams): string | number | boolean | undefined {
  if (type === 'boolean') {
    return value === true;
  }
  if (typeof value !== 'string' || value === '') {
    return undefined;
  }
  return type === 'number' ? Number(value) : value;
}

interface ItemParams {
  readonly item: ListItem;
  readonly value: TypedValue | undefined;
}

/** Os itens digitados, sejam as linhas ou os itens da lista. */
function entriesOf(
  value: TypedValue | undefined,
): readonly (TypedValue | undefined)[] {
  return typedLines(value) ?? typedItems(value).map((item) => item.value);
}

/** O item de grupo entra na lista quando a pessoa preencheu algo nele. */
function itemValue({ item, value }: ItemParams): unknown {
  return item.type === 'group'
    ? groupValue({ fields: item.fields, required: false, value })
    : simpleValue({ type: item.type, value });
}

function listValue({ item, value }: ItemParams): readonly unknown[] {
  return entriesOf(value)
    .map((entry) => itemValue({ item, value: entry }))
    .filter((entry) => entry !== undefined);
}

/** A pessoa preencheu o campo; a caixa conta desde que foi marcada uma vez, mesmo que depois desmarcada. */
function isFilled({ field, value }: FieldParams): boolean {
  if (field.type === 'boolean') {
    return value !== undefined;
  }
  if (field.type === 'group') {
    const typed = typedFields(value);
    return field.fields.some((inner) =>
      isFilled({ field: inner, value: typed[inner.name] }),
    );
  }
  return fieldValue({ field, value }) !== undefined;
}

interface GroupParams {
  readonly fields: readonly StructureField[];
  readonly required: boolean;
  readonly value: TypedValue | undefined;
}

/**
 * O objeto do grupo obrigatório ou em que a pessoa preencheu algo; o objeto sem nada dentro não vai.
 *
 * WHY: a caixa que ninguém tocou vale "não", e sozinha ela faria todo grupo opcional parecer preenchido.
 */
function groupValue({ fields, required, value }: GroupParams): unknown {
  const typed = typedFields(value);
  const wanted =
    required ||
    fields.some((field) => isFilled({ field, value: typed[field.name] }));
  const values = wanted ? payloadValues({ fields, typed }) : {};
  return Object.keys(values).length === 0 ? undefined : values;
}

interface FieldParams {
  readonly field: StructureField;
  readonly value: TypedValue | undefined;
}

/** O valor do campo no tipo dele; `undefined` quando ele está em branco. */
function fieldValue({ field, value }: FieldParams): unknown {
  if (field.type === 'group') {
    return groupValue({ ...field, value });
  }
  if (field.type === 'list') {
    const items = listValue({ item: field.item, value });
    return items.length === 0 ? undefined : items;
  }
  return simpleValue({ type: field.type, value });
}

/** A carga no tipo de cada campo, como o serviço a confere; o que está em branco fica de fora. */
export function payloadValues({
  fields,
  typed,
}: PayloadValuesParams): Record<string, unknown> {
  const values: Record<string, unknown> = {};
  for (const field of fields) {
    const value = fieldValue({ field, value: typed[field.name] });
    if (value !== undefined) {
      values[field.name] = value;
    }
  }
  return values;
}

/** Os itens preenchidos da lista têm todo o obrigatório de dentro. */
function areItemsComplete({ item, value }: ItemParams): boolean {
  if (item.type !== 'group') {
    return true;
  }
  const { fields } = item;
  return entriesOf(value)
    .filter((entry) => itemValue({ item, value: entry }) !== undefined)
    .every((entry) => isPayloadComplete({ fields, typed: typedFields(entry) }));
}

function isFieldComplete({ field, value }: FieldParams): boolean {
  if (fieldValue({ field, value }) === undefined) {
    return !field.required;
  }
  if (field.type === 'group') {
    return isPayloadComplete({
      fields: field.fields,
      typed: typedFields(value),
    });
  }
  return field.type !== 'list' || areItemsComplete({ item: field.item, value });
}

/**
 * Todo campo obrigatório está preenchido, e o de dentro de um grupo só conta quando o grupo é obrigatório ou foi
 * preenchido; a caixa de marcação sempre tem valor.
 */
export function isPayloadComplete({
  fields,
  typed,
}: PayloadValuesParams): boolean {
  return fields.every((field) =>
    isFieldComplete({ field, value: typed[field.name] }),
  );
}
