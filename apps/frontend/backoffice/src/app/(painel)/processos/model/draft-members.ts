import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import type { BaseElement, DocumentationEntry } from './declarations';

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
export function compact<T extends object>(value: T): T {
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
