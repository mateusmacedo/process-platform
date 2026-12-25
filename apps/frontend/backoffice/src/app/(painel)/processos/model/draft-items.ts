import { isRecord } from '@/shared/process/stored-values';

import {
  type ItemDefinition,
  type ItemKind,
  type ItemStructure,
  type SchemaProperty,
  TYPE_LANGUAGE,
} from './declarations';
import {
  compact,
  isFlag,
  isText,
  optional,
  readBase,
  readList,
  type Tally,
} from './draft-members';

function isKind(value: unknown): value is ItemKind {
  return value === 'information' || value === 'physical';
}

function isSchemaType(value: unknown): value is SchemaProperty['type'] {
  return value === 'string' || value === 'number' || value === 'boolean';
}

function isOptionList(value: unknown): value is string[] {
  return Array.isArray(value) && value.length > 0 && value.every(isText);
}

function isDate(value: unknown): value is 'date' {
  return value === 'date';
}

function readProperty(value: unknown, tally: Tally): SchemaProperty | null {
  if (!isRecord(value) || !isSchemaType(value.type)) {
    return null;
  }
  const record = value;
  return compact({
    type: value.type,
    title: optional({ record, member: 'title', isValid: isText, tally }),
    format: optional({ record, member: 'format', isValid: isDate, tally }),
    enum: optional({ record, member: 'enum', isValid: isOptionList, tally }),
    default: value.default,
  });
}

function readProperties(
  value: unknown,
  tally: Tally,
): Record<string, SchemaProperty> {
  const properties: Record<string, SchemaProperty> = {};
  if (!isRecord(value)) {
    if (value !== undefined) {
      tally.count += 1;
    }
    return properties;
  }
  for (const [name, raw] of Object.entries(value)) {
    const property = name.trim() === '' ? null : readProperty(raw, tally);
    if (property === null) {
      tally.count += 1;
    } else {
      properties[name] = property;
    }
  }
  return properties;
}

function readStructure(
  value: unknown,
  tally: Tally,
): ItemStructure | undefined {
  if (value === undefined || value === null) {
    return undefined;
  }
  if (!isRecord(value) || value.type !== 'object') {
    tally.count += 1;
    return undefined;
  }
  const properties = readProperties(value.properties, tally);
  const required = readList({
    value: value.required,
    read: (name) => (isText(name) && name in properties ? name : null),
    tally,
  });
  return compact({
    $schema: value.$schema === TYPE_LANGUAGE ? TYPE_LANGUAGE : undefined,
    type: 'object' as const,
    additionalProperties:
      value.additionalProperties === false ? (false as const) : undefined,
    properties,
    required: required.length === 0 ? undefined : required,
  });
}

export function readItem(value: unknown, tally: Tally): ItemDefinition | null {
  if (!isRecord(value)) {
    return null;
  }
  const base = readBase(value, tally);
  if (base === null) {
    return null;
  }
  return compact({
    ...base,
    kind: optional({ record: value, member: 'kind', isValid: isKind, tally }),
    collection: optional({
      record: value,
      member: 'collection',
      isValid: isFlag,
      tally,
    }),
    structure: readStructure(value.structure, tally),
  });
}
