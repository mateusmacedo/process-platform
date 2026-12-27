import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import type {
  ContractReading,
  ListedOperation,
  ReadNotice,
  ReadSource,
} from './contract-reading-contract';

function hasTexts(value: UnknownRecord, ...members: string[]): boolean {
  return members.every((member) => typeof value[member] === 'string');
}

function textOrNull(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

function toSource(value: unknown): ReadSource | null {
  if (!isRecord(value) || !hasTexts(value, 'format', 'title')) {
    return null;
  }
  const { format, title, version } = value;
  return {
    format: format as string,
    title: title as string,
    version: textOrNull(version),
  };
}

function toListed(value: unknown): ListedOperation | null {
  if (
    !isRecord(value) ||
    !hasTexts(value, 'sourceKey', 'name', 'transport', 'summary')
  ) {
    return null;
  }
  return {
    ...(value as unknown as ListedOperation),
    refusal: textOrNull(value.refusal),
  };
}

function toNotice(value: unknown): ReadNotice | null {
  if (!isRecord(value) || !hasTexts(value, 'code', 'path', 'message')) {
    return null;
  }
  return value as unknown as ReadNotice;
}

/** A leitura do arquivo; `null` quando a resposta não é a do contrato da rota. */
export function toContractReading(value: unknown): ContractReading | null {
  if (!isRecord(value)) {
    return null;
  }
  const source = toSource(value.source);
  const operations = listOf(value.operations, toListed);
  const notices = listOf(value.notices, toNotice);
  const { declarations = null } = value;
  if (
    source === null ||
    operations === null ||
    notices === null ||
    (declarations !== null && !isRecord(declarations))
  ) {
    return null;
  }
  return { source, operations, declarations, notices };
}
