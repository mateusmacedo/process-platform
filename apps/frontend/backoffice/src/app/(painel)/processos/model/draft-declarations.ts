import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import type { DataMapping, EventInput, EventOutput } from './blocks';
import {
  type BaseElement,
  type CorrelationKey,
  type CorrelationProperty,
  type CorrelationPropertyBinding,
  type CorrelationSubscription,
  type Declarations,
  type DocumentationEntry,
  type ErrorDeclaration,
  type EscalationDeclaration,
  type EventDefinition,
  type EventDefinitionType,
  type ItemDefinition,
  type ItemKind,
  type ItemStructure,
  type MessageDeclaration,
  type RetrievalExpression,
  type SchemaProperty,
  type SignalDeclaration,
  TYPE_LANGUAGE,
} from './declarations';
import {
  type CodeMember,
  EVENT_DEFINITION_TYPES,
  type StructureMember,
} from './event-types';

/** Contador do que o rascunho tinha fora da regra e saiu na leitura. */
export interface Tally {
  count: number;
}

interface ListParams<T> {
  readonly value: unknown;
  readonly read: (item: unknown, tally: Tally) => T | null;
  readonly tally: Tally;
}

/** Os itens que dá para ler; o que não é lista ou não se lê conta como ajuste. */
export function readList<T>(params: ListParams<T>): T[] {
  const { value, read, tally } = params;
  if (value === undefined) {
    return [];
  }
  if (!Array.isArray(value)) {
    tally.count += 1;
    return [];
  }
  const items: T[] = [];
  for (const item of value) {
    const parsed = read(item, tally);
    if (parsed === null) {
      tally.count += 1;
    } else {
      items.push(parsed);
    }
  }
  return items;
}

interface OptionalParams<T> {
  readonly record: UnknownRecord;
  readonly member: string;
  readonly isValid: (value: unknown) => value is T;
  readonly tally: Tally;
}

/** O membro opcional, quando tem o tipo esperado; com outro tipo, sai e conta como ajuste. */
export function optional<T>(params: OptionalParams<T>): T | undefined {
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

export function isText(value: unknown): value is string {
  return typeof value === 'string';
}

export function isFlag(value: unknown): value is boolean {
  return typeof value === 'boolean';
}

/** A lista só com os membros que têm valor. */
function compact<T extends object>(value: T): T {
  return Object.fromEntries(
    Object.entries(value).filter(([, member]) => member !== undefined),
  ) as T;
}

function readDocumentation(item: unknown): DocumentationEntry | null {
  if (!isRecord(item) || !isText(item.text)) {
    return null;
  }
  return compact({
    text: item.text,
    textFormat: isText(item.textFormat) ? item.textFormat : undefined,
  });
}

export function readBase(
  value: UnknownRecord,
  tally: Tally,
): BaseElement | null {
  if (!isText(value.id) || value.id === '') {
    return null;
  }
  const documentation = readList({
    value: value.documentation,
    read: readDocumentation,
    tally,
  });
  const extensionElements = optional({
    record: value,
    member: 'extensionElements',
    isValid: isRecord,
    tally,
  });
  return compact({
    id: value.id,
    documentation: documentation.length === 0 ? undefined : documentation,
    extensionElements,
  });
}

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

function readItem(value: unknown, tally: Tally): ItemDefinition | null {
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

interface DeclarationParams {
  readonly value: unknown;
  readonly tally: Tally;
  /** O nome do membro do código, ausente no sinal e na mensagem. */
  readonly codeMember?: CodeMember;
  readonly structureMember?: StructureMember;
}

function readDeclared(params: DeclarationParams) {
  const { value, tally, codeMember, structureMember = 'structureRef' } = params;
  if (!isRecord(value) || !isText(value.name)) {
    return null;
  }
  const base = readBase(value, tally);
  if (base === null) {
    return null;
  }
  const record = value;
  const code =
    codeMember === undefined
      ? undefined
      : optional({ record, member: codeMember, isValid: isText, tally });
  return compact({
    ...base,
    name: value.name,
    ...(codeMember === undefined ? {} : { [codeMember]: code }),
    [structureMember]: optional({
      record,
      member: structureMember,
      isValid: isText,
      tally,
    }),
  });
}

function readError(value: unknown, tally: Tally): ErrorDeclaration | null {
  return readDeclared({ value, tally, codeMember: 'errorCode' });
}

function readEscalation(
  value: unknown,
  tally: Tally,
): EscalationDeclaration | null {
  return readDeclared({ value, tally, codeMember: 'escalationCode' });
}

function readSignal(value: unknown, tally: Tally): SignalDeclaration | null {
  return readDeclared({ value, tally });
}

function readMessage(value: unknown, tally: Tally): MessageDeclaration | null {
  const message = readDeclared({ value, tally, structureMember: 'itemRef' });
  if (message === null || !isRecord(value)) {
    return null;
  }
  const retention = optional({
    record: value,
    member: 'retention',
    isValid: isText,
    tally,
  });
  return compact({ ...message, retention });
}

/** WHY: o id da expressão é opcional, e a leitura comum o exige; sem ele, vale um provisório, que não é gravado. */
function readExpressionBase(value: UnknownRecord, tally: Tally) {
  const hasId = isText(value.id) && value.id !== '';
  const base = readBase(hasId ? value : { ...value, id: 'expressao' }, tally);
  return { ...base, id: hasId ? base?.id : undefined };
}

function readRetrievalExpression(
  value: unknown,
  tally: Tally,
): RetrievalExpression | null {
  if (!isRecord(value)) {
    return null;
  }
  const { messageRef, messagePath } = value;
  if (!isText(messageRef) || !isText(messagePath)) {
    return null;
  }
  const record = value;
  return compact({
    ...readExpressionBase(value, tally),
    messageRef,
    messagePath,
    language: optional({ record, member: 'language', isValid: isText, tally }),
  });
}

function readCorrelationProperty(
  value: unknown,
  tally: Tally,
): CorrelationProperty | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null) {
    return null;
  }
  const record = value;
  return compact({
    ...base,
    name: optional({ record, member: 'name', isValid: isText, tally }),
    type: optional({ record, member: 'type', isValid: isText, tally }),
    retrievalExpressions: readList({
      value: value.retrievalExpressions,
      read: readRetrievalExpression,
      tally,
    }),
  });
}

function readCorrelationKey(
  value: unknown,
  tally: Tally,
): CorrelationKey | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null) {
    return null;
  }
  return compact({
    ...base,
    name: optional({ record: value, member: 'name', isValid: isText, tally }),
    correlationPropertyRefs: readList({
      value: value.correlationPropertyRefs,
      read: (ref) => (isText(ref) && ref !== '' ? ref : null),
      tally,
    }),
  });
}

function readPropertyBinding(
  value: unknown,
  tally: Tally,
): CorrelationPropertyBinding | null {
  if (!isRecord(value)) {
    return null;
  }
  const { correlationPropertyRef, dataPath } = value;
  if (!isText(correlationPropertyRef) || !isText(dataPath)) {
    return null;
  }
  const record = value;
  return compact({
    ...readExpressionBase(value, tally),
    correlationPropertyRef,
    dataPath,
    language: optional({ record, member: 'language', isValid: isText, tally }),
  });
}

function readCorrelationSubscription(
  value: unknown,
  tally: Tally,
): CorrelationSubscription | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null || !isText(value.correlationKeyRef)) {
    return null;
  }
  const { bindings } = value;
  return {
    ...base,
    correlationKeyRef: value.correlationKeyRef,
    bindings: readList({ value: bindings, read: readPropertyBinding, tally }),
  };
}

function isDefinitionType(value: unknown): value is EventDefinitionType {
  return (EVENT_DEFINITION_TYPES as readonly unknown[]).includes(value);
}

/** Uma definição de evento; o tipo que o motor não executa não se lê. */
export function readDefinition(
  value: unknown,
  tally: Tally,
): EventDefinition | null {
  if (!isRecord(value) || !isDefinitionType(value.type)) {
    return null;
  }
  const base = readBase(value, tally);
  if (base === null) {
    return null;
  }
  const member = `${value.type}Ref` as const;
  return compact({
    ...base,
    type: value.type,
    [member]: optional({ record: value, member, isValid: isText, tally }),
  }) as EventDefinition;
}

/** O que dá para ler dos campos de definição de um bloco e se algo saiu. */
export interface EventRead<T> {
  readonly value: readonly T[] | undefined;
  readonly adjusted: boolean;
}

function readEvent<T>(
  value: unknown,
  read: (item: unknown, tally: Tally) => T | null,
): EventRead<T> {
  if (value === undefined) {
    return { value: undefined, adjusted: false };
  }
  const tally: Tally = { count: 0 };
  const items = readList({ value, read, tally });
  return {
    value: items.length === 0 ? undefined : items,
    adjusted: tally.count > 0,
  };
}

export function readEventDefinitions(
  value: unknown,
): EventRead<EventDefinition> {
  return readEvent(value, readDefinition);
}

export function readDefinitionRefs(value: unknown): EventRead<string> {
  return readEvent(value, (item) =>
    isText(item) && item !== '' ? item : null,
  );
}

function readMapping(value: unknown): DataMapping | null {
  if (!isRecord(value) || !isText(value.id) || !isText(value.key)) {
    return null;
  }
  if (!isText(value.expression)) {
    return null;
  }
  return { id: value.id, key: value.key, expression: value.expression };
}

function readInput(value: unknown, tally: Tally): EventInput | null {
  if (!isRecord(value) || !isText(value.definitionId)) {
    return null;
  }
  const mappings = readList({
    value: value.mappings,
    read: readMapping,
    tally,
  });
  return { definitionId: value.definitionId, mappings };
}

export function readEventInputs(value: unknown): EventRead<EventInput> {
  return readEvent(value, readInput);
}

function readOutput(value: unknown): EventOutput | null {
  if (!isRecord(value) || !isText(value.definitionId) || !isText(value.key)) {
    return null;
  }
  return { definitionId: value.definitionId, key: value.key };
}

export function readEventOutputs(value: unknown): EventRead<EventOutput> {
  return readEvent(value, readOutput);
}

/** As definições do processo lidas de um rascunho; `undefined` quando o documento não as traz. */
export function readDeclarations(
  value: unknown,
  tally: Tally,
): Declarations | undefined {
  if (value === undefined) {
    return undefined;
  }
  if (!isRecord(value)) {
    tally.count += 1;
    return undefined;
  }
  return {
    itemDefinitions: readList({
      value: value.itemDefinitions,
      read: readItem,
      tally,
    }),
    errors: readList({ value: value.errors, read: readError, tally }),
    escalations: readList({
      value: value.escalations,
      read: readEscalation,
      tally,
    }),
    signals: readList({ value: value.signals, read: readSignal, tally }),
    messages: readList({ value: value.messages, read: readMessage, tally }),
    correlationProperties: readList({
      value: value.correlationProperties,
      read: readCorrelationProperty,
      tally,
    }),
    correlationKeys: readList({
      value: value.correlationKeys,
      read: readCorrelationKey,
      tally,
    }),
    correlationSubscriptions: readList({
      value: value.correlationSubscriptions,
      read: readCorrelationSubscription,
      tally,
    }),
    eventDefinitions: readList({
      value: value.eventDefinitions,
      read: readDefinition,
      tally,
    }),
  };
}
