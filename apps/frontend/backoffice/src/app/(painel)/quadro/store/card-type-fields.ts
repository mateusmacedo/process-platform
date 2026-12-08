import {
  isFilledText,
  isRecord,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import type {
  CardFieldDefinition,
  CardFieldType,
  CardFieldValue,
} from '../model/card-field-types';

const SCHEMA_DIALECT = 'https://json-schema.org/draft/2020-12/schema';
const DATE_FORMAT = 'date';
const FIELD_TYPES: ReadonlySet<string> = new Set([
  'string',
  'number',
  'boolean',
]);

function isFieldType(value: unknown): value is CardFieldType {
  return typeof value === 'string' && FIELD_TYPES.has(value);
}

function isFieldValue(value: unknown): value is CardFieldValue {
  return (
    typeof value === 'string' ||
    typeof value === 'number' ||
    typeof value === 'boolean'
  );
}

function optionsOf(value: unknown): CardFieldValue[] | undefined {
  if (!Array.isArray(value)) {
    return undefined;
  }
  const options: CardFieldValue[] = [];
  for (const option of value) {
    if (isFieldValue(option)) {
      options.push(option);
    }
  }
  return options;
}

interface FieldParams {
  readonly name: string;
  readonly value: unknown;
  readonly required: ReadonlySet<string>;
}

function toField(params: FieldParams): CardFieldDefinition | null {
  const { name, value, required } = params;
  if (!isRecord(value) || !isFieldType(value.type)) {
    return null;
  }
  return {
    name,
    title: isFilledText(value.title) ? value.title : name,
    type: value.type,
    date: value.format === DATE_FORMAT ? true : undefined,
    options: optionsOf(value.enum),
    defaultValue: isFieldValue(value.default) ? value.default : undefined,
    required: required.has(name),
  };
}

function requiredOf(schema: UnknownRecord): ReadonlySet<string> {
  const names = new Set<string>();
  if (Array.isArray(schema.required)) {
    for (const name of schema.required) {
      if (typeof name === 'string') {
        names.add(name);
      }
    }
  }
  return names;
}

/**
 * Os campos do tipo a partir do recorte de JSON Schema 2020-12 que o serviço guarda, na ordem das `properties`; o campo
 * fora do recorte fica de fora.
 */
export function fieldsOfSchema(schema: UnknownRecord): CardFieldDefinition[] {
  const fields: CardFieldDefinition[] = [];
  if (!isRecord(schema.properties)) {
    return fields;
  }
  const required = requiredOf(schema);
  for (const [name, value] of Object.entries(schema.properties)) {
    const field = toField({ name, value, required });
    if (field !== null) {
      fields.push(field);
    }
  }
  return fields;
}

function propertyOf(field: CardFieldDefinition): UnknownRecord {
  const property: Record<string, unknown> = {
    type: field.type,
    title: field.title,
  };
  if (field.date) {
    property.format = DATE_FORMAT;
  }
  if (field.options !== undefined) {
    property.enum = field.options;
  }
  if (field.defaultValue !== undefined) {
    property.default = field.defaultValue;
  }
  return property;
}

/** O recorte de JSON Schema 2020-12 que o serviço guarda, a partir dos campos do tipo, na ordem da tela. */
export function schemaOfFields(
  fields: readonly CardFieldDefinition[],
): UnknownRecord {
  const properties: Record<string, UnknownRecord> = {};
  const required: string[] = [];
  for (const field of fields) {
    properties[field.name] = propertyOf(field);
    if (field.required) {
      required.push(field.name);
    }
  }
  return {
    $schema: SCHEMA_DIALECT,
    type: 'object',
    additionalProperties: false,
    properties,
    required,
  };
}

/** Os valores dos campos do card, sem o que não é texto, número ou sim e não. */
export function fieldValuesOf(
  values: UnknownRecord,
): Readonly<Record<string, CardFieldValue>> {
  const kept: Record<string, CardFieldValue> = {};
  for (const [name, value] of Object.entries(values)) {
    if (isFieldValue(value)) {
      kept[name] = value;
    }
  }
  return kept;
}
