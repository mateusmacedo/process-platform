/** O valor guardado, calculado ou simulado como a pessoa lê, do texto simples ao objeto com listas dentro. */
import { isFileReference } from './file-reference';
import { rowsText } from './group-rows';
import { calendarDate } from './item-values';
import { isRecord, type UnknownRecord } from './stored-values';

const ITEM_SEPARATOR = ', ';
const MEMBER_SEPARATOR = '; ';
const CHECKED_TEXT = 'Sim';
const UNCHECKED_TEXT = 'Não';
/** O que não tem valor, como a posição de um item do "para cada" que ficou sem o campo. */
export const NO_VALUE_TEXT = '—';

/** O que a tela sabe de um valor além dele. */
export interface ValueShape {
  /** O nome mostrado; vazio, vale a chave do valor. */
  readonly label: string;
  /** O valor, ou cada item da lista, é uma data guardada como `AAAA-MM-DD`. */
  readonly date: boolean;
  /** O que há dentro do objeto, ou de cada objeto da lista, pela chave e na ordem em que a tela o mostra. */
  readonly members: ReadonlyMap<string, ValueShape>;
}

const UNKNOWN_SHAPE: ValueShape = {
  label: '',
  date: false,
  members: new Map(),
};

export interface StoredTextParams {
  readonly value: unknown;
  readonly shape?: ValueShape;
}

interface ShapedValue {
  readonly value: unknown;
  readonly shape: ValueShape;
}

export interface RowTextParams {
  readonly value: UnknownRecord;
  readonly shape?: ValueShape;
}

interface ShapedObject extends RowTextParams {
  readonly shape: ValueShape;
}

function isObject(value: unknown): value is UnknownRecord {
  return isRecord(value) && !isFileReference(value);
}

function hasStructure(value: unknown): boolean {
  return Array.isArray(value) || isObject(value);
}

function simpleText({ value, shape }: ShapedValue): string {
  if (value === null || value === undefined) {
    return NO_VALUE_TEXT;
  }
  if (typeof value === 'boolean') {
    return value ? CHECKED_TEXT : UNCHECKED_TEXT;
  }
  if (isFileReference(value)) {
    return value.name;
  }
  const text = typeof value === 'string' ? value : JSON.stringify(value);
  return shape.date ? (calendarDate(text) ?? text) : text;
}

/** As chaves do objeto: as que a tela conhece, na ordem delas, e depois as outras, como vieram. */
function orderedKeys({ value, shape }: ShapedObject): readonly string[] {
  const known = [...shape.members.keys()].filter((key) =>
    Object.hasOwn(value, key),
  );
  const others = Object.keys(value).filter((key) => !shape.members.has(key));
  return [...known, ...others];
}

/** NOTE: a linha só de valores simples usa a vírgula, como o histórico de um grupo a mostra. */
function rowSeparator(row: UnknownRecord): string {
  return Object.values(row).some(hasStructure)
    ? MEMBER_SEPARATOR
    : ITEM_SEPARATOR;
}

interface MembersTextParams extends ShapedObject {
  readonly separator: string;
}

/** Os campos de um objeto, cada um com o nome dele: `Nome: Ana; Cidade: Recife`. */
function membersText({ value, shape, separator }: MembersTextParams): string {
  const texts: string[] = [];
  for (const key of orderedKeys({ value, shape })) {
    const member = shape.members.get(key) ?? UNKNOWN_SHAPE;
    const text = innerText({ value: value[key], shape: member });
    texts.push(`${member.label || key}: ${text}`);
  }
  return texts.length === 0 ? NO_VALUE_TEXT : texts.join(separator);
}

/** Um item de uma lista de objetos, ou a linha de um grupo: `Nome: Ana, Documento: 111`. */
export function rowText({
  value,
  shape = UNKNOWN_SHAPE,
}: RowTextParams): string {
  return membersText({ value, shape, separator: rowSeparator(value) });
}

/** O objeto e o item de dentro de outro valor vão entre parênteses, para não se misturarem com os campos ao redor. */
function innerText({ value, shape }: ShapedValue): string {
  if (Array.isArray(value)) {
    const texts = value.map((item) =>
      isObject(item)
        ? `(${rowText({ value: item, shape })})`
        : simpleText({ value: item, shape }),
    );
    return texts.join(ITEM_SEPARATOR);
  }
  return isObject(value)
    ? `(${membersText({ value, shape, separator: MEMBER_SEPARATOR })})`
    : simpleText({ value, shape });
}

/**
 * O valor como a pessoa lê: a marca vira "Sim" ou "Não"; a data, `DD/MM/AAAA`; o arquivo, o nome dele; a lista, os
 * itens separados por vírgula; o objeto, `Nome: Ana; Cidade: Recife`; e a lista de objetos, uma linha por item.
 */
export function storedText({
  value,
  shape = UNKNOWN_SHAPE,
}: StoredTextParams): string {
  if (Array.isArray(value) && value.some(isObject)) {
    return rowsText(
      value.map((item) =>
        isObject(item)
          ? rowText({ value: item, shape })
          : simpleText({ value: item, shape }),
      ),
    );
  }
  return isObject(value)
    ? membersText({ value, shape, separator: MEMBER_SEPARATOR })
    : innerText({ value, shape });
}
