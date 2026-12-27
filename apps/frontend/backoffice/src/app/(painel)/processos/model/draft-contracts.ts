/** Leitura do contrato importado de um rascunho: o que tem a forma certa volta inteiro, sem perder membro nenhum. */
import {
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import {
  compact,
  isText,
  optional,
  readBase,
  readList,
  type Tally,
} from './draft-members';
import {
  type EndPointDeclaration,
  HTTP_PLACES,
  type ServiceBinding,
  type ServiceContract,
} from './service-contracts';

type RecordCheck = (value: UnknownRecord) => boolean;

function isListOf(value: unknown, check: RecordCheck): boolean {
  return (
    Array.isArray(value) && value.every((item) => isRecord(item) && check(item))
  );
}

function hasTexts(value: UnknownRecord, ...members: string[]): boolean {
  return members.every((member) => isText(value[member]));
}

function isHttpInput(value: UnknownRecord): boolean {
  const place = knownOption({ value: value.in, options: HTTP_PLACES });
  return hasTexts(value, 'field', 'name') && place !== undefined;
}

function isHttpBlock(value: unknown): boolean {
  return (
    isRecord(value) &&
    hasTexts(value, 'method', 'path') &&
    isListOf(value.input, isHttpInput) &&
    isListOf(value.output, (field) => hasTexts(field, 'field', 'name')) &&
    isListOf(
      value.faults,
      (fault) => isText(fault.errorRef) && typeof fault.status === 'number',
    )
  );
}

function isElement(value: unknown): boolean {
  return isRecord(value) && isText(value.name);
}

function isSoapMessage(value: unknown): boolean {
  return (
    isRecord(value) &&
    isElement(value.element) &&
    isListOf(value.parts, (part) => hasTexts(part, 'path', 'name'))
  );
}

function isSoapBlock(value: unknown): boolean {
  return (
    isRecord(value) &&
    (value.version === '1.1' || value.version === '1.2') &&
    isSoapMessage(value.input) &&
    (value.output === undefined || isSoapMessage(value.output)) &&
    isListOf(
      value.faults,
      (fault) => isText(fault.errorRef) && isElement(fault.element),
    )
  );
}

/** O vínculo como foi lido; `null` quando ele não tem a forma do transporte dele. */
export function readBinding(value: unknown): ServiceBinding | null {
  if (!isRecord(value) || !hasTexts(value, 'id', 'sourceKey')) {
    return null;
  }
  const { transport } = value;
  const known =
    (transport === 'http' && isHttpBlock(value.http)) ||
    (transport === 'soap' && isSoapBlock(value.soap));
  return known ? (value as unknown as ServiceBinding) : null;
}

export function readEndPoint(
  value: unknown,
  tally: Tally,
): EndPointDeclaration | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null) {
    return null;
  }
  const readText = (member: string) =>
    optional({ record: value, member, isValid: isText, tally });
  return compact({
    ...base,
    name: readText('name'),
    connectionId: readText('connectionId'),
  });
}

export function readContract(
  value: unknown,
  tally: Tally,
): ServiceContract | null {
  if (!isRecord(value) || !hasTexts(value, 'id', 'name', 'endPointRef')) {
    return null;
  }
  const { source } = value;
  if (!isRecord(source) || !isText(source.format)) {
    return null;
  }
  const bindings = readList({
    value: value.bindings,
    read: readBinding,
    tally,
  });
  return { ...(value as unknown as ServiceContract), bindings };
}
