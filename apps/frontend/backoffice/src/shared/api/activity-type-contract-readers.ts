import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import {
  ACTIVITY_CATEGORIES,
  ACTIVITY_VALUE_TYPES,
  type ActivityProperty,
  type ActivityType,
} from './activity-type-contract';
import { CONNECTION_TYPES } from './connection-contract';

const DATE_FORMAT = 'date';

function isTextList(value: unknown): value is readonly string[] {
  return (
    Array.isArray(value) && value.every((item) => typeof item === 'string')
  );
}

interface PropertyParams {
  readonly name: string;
  readonly value: unknown;
  readonly required: ReadonlySet<string>;
}

/** A propriedade no recorte do ADR 0035; `null` quando ela sai dele (tipo, formato, lista de valores ou título). */
function toProperty(params: PropertyParams): ActivityProperty | null {
  const { name, value, required } = params;
  if (!isRecord(value) || !isFilledText(value.title)) {
    return null;
  }
  const type = knownOption({
    value: value.type,
    options: ACTIVITY_VALUE_TYPES,
  });
  if (type === undefined) {
    return null;
  }
  const { format, enum: options } = value;
  const textOnly = format !== undefined || options !== undefined;
  if (textOnly && type !== 'string') {
    return null;
  }
  if (format !== undefined && format !== DATE_FORMAT) {
    return null;
  }
  if (options !== undefined && !isTextList(options)) {
    return null;
  }
  return {
    name,
    title: value.title,
    type,
    date: format === DATE_FORMAT,
    options: options ?? [],
    required: required.has(name),
  };
}

function requiredNames(schema: UnknownRecord): ReadonlySet<string> | null {
  const { required } = schema;
  if (required === undefined) {
    return new Set();
  }
  return isTextList(required) ? new Set(required) : null;
}

/** As propriedades do esquema, na ordem em que ele as declara; `null` se uma delas sai do recorte. */
function toProperties(value: unknown): readonly ActivityProperty[] | null {
  if (!isRecord(value) || !isRecord(value.properties)) {
    return null;
  }
  const required = requiredNames(value);
  if (required === null) {
    return null;
  }
  const properties: ActivityProperty[] = [];
  for (const [name, schema] of Object.entries(value.properties)) {
    const property = toProperty({ name, value: schema, required });
    if (property === null) {
      return null;
    }
    properties.push(property);
  }
  return properties;
}

/** Lê uma entrada do catálogo; `null` quando falta um campo do contrato ou um esquema sai do recorte. */
export function toActivityType(value: unknown): ActivityType | null {
  if (!isRecord(value)) {
    return null;
  }
  const { name, version, title } = value;
  const category = knownOption({
    value: value.category,
    options: ACTIVITY_CATEGORIES,
  });
  const connectionType = knownOption({
    value: value.connectionType,
    options: CONNECTION_TYPES,
  });
  const input = toProperties(value.input);
  const output = toProperties(value.output);
  if (
    !isFilledText(name) ||
    !isPositiveInteger(version) ||
    !isFilledText(title) ||
    category === undefined ||
    connectionType === undefined ||
    input === null ||
    output === null
  ) {
    return null;
  }
  const description =
    typeof value.description === 'string' ? value.description : '';
  return {
    name,
    version,
    title,
    description,
    category,
    connectionType,
    input,
    output,
    ...(value.contract === 'operation' ? { contract: 'operation' } : {}),
  };
}

/**
 * Lê a lista `{ items }` do catálogo. A entrada que o painel não entende sai e as outras ficam: uma versão nova fora do
 * formato não impede o uso das que o painel conhece.
 */
export function toActivityTypes(
  value: unknown,
): readonly ActivityType[] | null {
  if (!isRecord(value) || !Array.isArray(value.items)) {
    return null;
  }
  const entries: ActivityType[] = [];
  for (const item of value.items) {
    const entry = toActivityType(item);
    if (entry !== null) {
      entries.push(entry);
    }
  }
  return entries;
}
