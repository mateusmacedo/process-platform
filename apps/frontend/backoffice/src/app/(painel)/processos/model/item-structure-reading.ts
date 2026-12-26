import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import {
  type ItemStructure,
  type ListItemSchema,
  type ObjectProperty,
  type SchemaProperty,
  type StructureProperty,
  TYPE_LANGUAGE,
} from './declarations';

/** Contador do que a estrutura tinha fora do recorte e saiu na leitura. */
export interface StructureTally {
  count: number;
}

type SimpleSchema = Pick<SchemaProperty, 'type' | 'format' | 'enum'>;
type GroupSchema = Omit<ObjectProperty, 'title'>;

const GROUP_MEMBERS = [
  'type',
  'properties',
  'required',
  'additionalProperties',
];
const SIMPLE_MEMBERS = ['type', 'format', 'enum'];

const ACCEPTED_IN_ROOT = new Set(['$schema', ...GROUP_MEMBERS]);
const ACCEPTED_IN_GROUP = new Set(['title', ...GROUP_MEMBERS]);
const ACCEPTED_IN_LIST = new Set(['type', 'title', 'items']);
const ACCEPTED_IN_SIMPLE = new Set(['title', 'default', ...SIMPLE_MEMBERS]);
const ACCEPTED_IN_GROUP_ITEM = new Set(GROUP_MEMBERS);
const ACCEPTED_IN_SIMPLE_ITEM = new Set(SIMPLE_MEMBERS);

function isText(value: unknown): value is string {
  return typeof value === 'string';
}

function isSimpleType(value: unknown): value is SchemaProperty['type'] {
  return value === 'string' || value === 'number' || value === 'boolean';
}

function isOptionList(value: unknown): value is string[] {
  return Array.isArray(value) && value.length > 0 && value.every(isText);
}

function isDate(value: unknown): value is 'date' {
  return value === 'date';
}

function isClosed(value: unknown): value is false {
  return value === false;
}

function isTypeLanguage(value: unknown): value is typeof TYPE_LANGUAGE {
  return value === TYPE_LANGUAGE;
}

interface MemberParams<T> {
  readonly record: UnknownRecord;
  readonly member: string;
  readonly isValid: (value: unknown) => value is T;
  readonly tally: StructureTally;
}

/** O membro opcional, quando tem o valor esperado; com outro, sai e conta como ajuste. */
function optionalMember<T>(params: MemberParams<T>): T | undefined {
  const { record, member, isValid, tally } = params;
  const value = record[member];
  if (value === undefined || value === null) {
    return undefined;
  }
  if (isValid(value)) {
    return value;
  }
  tally.count += 1;
  return undefined;
}

/** O objeto só com os membros que têm valor. */
function withoutAbsent<T extends object>(value: T): T {
  const present = Object.entries(value).filter(
    ([, member]) => member !== undefined,
  );
  return Object.fromEntries(present) as T;
}

interface UnknownMembersParams {
  readonly record: UnknownRecord;
  readonly accepted: ReadonlySet<string>;
  readonly tally: StructureTally;
}

/** WHY: o que o recorte não conhece sai do documento ao salvar; contado, ele aparece no aviso de ajuste do rascunho. */
function countUnknownMembers(params: UnknownMembersParams) {
  const { record, accepted, tally } = params;
  for (const member of Object.keys(record)) {
    if (!accepted.has(member)) {
      tally.count += 1;
    }
  }
}

function readSimple(
  record: UnknownRecord,
  tally: StructureTally,
): SimpleSchema | null {
  if (!isSimpleType(record.type)) {
    return null;
  }
  return {
    type: record.type,
    format: optionalMember({
      record,
      member: 'format',
      isValid: isDate,
      tally,
    }),
    enum: optionalMember({
      record,
      member: 'enum',
      isValid: isOptionList,
      tally,
    }),
  };
}

function readListItem(
  value: unknown,
  tally: StructureTally,
): ListItemSchema | null {
  if (!isRecord(value)) {
    return null;
  }
  if (value.type === 'object') {
    countUnknownMembers({
      record: value,
      accepted: ACCEPTED_IN_GROUP_ITEM,
      tally,
    });
    return withoutAbsent(readGroup(value, tally));
  }
  const simple = readSimple(value, tally);
  if (simple === null) {
    return null;
  }
  countUnknownMembers({
    record: value,
    accepted: ACCEPTED_IN_SIMPLE_ITEM,
    tally,
  });
  return withoutAbsent(simple);
}

function readList(
  record: UnknownRecord,
  tally: StructureTally,
): StructureProperty | null {
  const items = readListItem(record.items, tally);
  if (items === null) {
    return null;
  }
  countUnknownMembers({ record, accepted: ACCEPTED_IN_LIST, tally });
  return withoutAbsent({
    type: 'array' as const,
    title: optionalMember({ record, member: 'title', isValid: isText, tally }),
    items,
  });
}

function readProperty(
  value: unknown,
  tally: StructureTally,
): StructureProperty | null {
  if (!isRecord(value)) {
    return null;
  }
  if (value.type === 'array') {
    return readList(value, tally);
  }
  const record = value;
  const title = optionalMember({
    record,
    member: 'title',
    isValid: isText,
    tally,
  });
  if (value.type === 'object') {
    countUnknownMembers({ record, accepted: ACCEPTED_IN_GROUP, tally });
    return withoutAbsent({ ...readGroup(record, tally), title });
  }
  const simple = readSimple(record, tally);
  if (simple === null) {
    return null;
  }
  countUnknownMembers({ record, accepted: ACCEPTED_IN_SIMPLE, tally });
  return withoutAbsent({ ...simple, title, default: record.default });
}

/**
 * Os campos de um objeto, na ordem em que o documento os declara.
 *
 * WHY: `Object.fromEntries` cria a propriedade mesmo quando o campo se chama `__proto__`, que o `process` aceita e a
 * atribuição direta perderia.
 */
function readProperties(
  value: unknown,
  tally: StructureTally,
): Record<string, StructureProperty> {
  if (!isRecord(value)) {
    tally.count += 1;
    return {};
  }
  const properties: [name: string, schema: StructureProperty][] = [];
  for (const [name, raw] of Object.entries(value)) {
    const property = name.trim() === '' ? null : readProperty(raw, tally);
    if (property === null) {
      tally.count += 1;
    } else {
      properties.push([name, property]);
    }
  }
  return Object.fromEntries(properties);
}

interface RequiredParams {
  readonly value: unknown;
  /** Os campos que o objeto tem de fato. */
  readonly names: ReadonlySet<string>;
  readonly tally: StructureTally;
}

function readRequired(params: RequiredParams): string[] | undefined {
  const { value, names, tally } = params;
  if (value === undefined || value === null) {
    return undefined;
  }
  if (!Array.isArray(value)) {
    tally.count += 1;
    return undefined;
  }
  const required: string[] = [];
  for (const name of value) {
    if (isText(name) && names.has(name)) {
      required.push(name);
    } else {
      tally.count += 1;
    }
  }
  return required.length === 0 ? undefined : required;
}

function readGroup(record: UnknownRecord, tally: StructureTally): GroupSchema {
  const { properties: declared } = record;
  const properties =
    declared === undefined ? undefined : readProperties(declared, tally);
  return {
    type: 'object',
    additionalProperties: optionalMember({
      record,
      member: 'additionalProperties',
      isValid: isClosed,
      tally,
    }),
    properties,
    required: readRequired({
      value: record.required,
      names: new Set(Object.keys(properties ?? {})),
      tally,
    }),
  };
}

/**
 * A estrutura de um item de dados lida do documento, com os grupos e as listas de dentro; `undefined` quando o item não
 * a declara ou quando ela não descreve um objeto.
 */
export function readItemStructure(
  value: unknown,
  tally: StructureTally,
): ItemStructure | undefined {
  if (value === undefined || value === null) {
    return undefined;
  }
  if (!isRecord(value) || value.type !== 'object') {
    tally.count += 1;
    return undefined;
  }
  countUnknownMembers({ record: value, accepted: ACCEPTED_IN_ROOT, tally });
  const group = readGroup(value, tally);
  return withoutAbsent({
    $schema: optionalMember({
      record: value,
      member: '$schema',
      isValid: isTypeLanguage,
      tally,
    }),
    ...group,
    properties: group.properties ?? {},
  });
}
