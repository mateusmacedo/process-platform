import { isRecord } from '@/shared/process/stored-values';

import {
  compact,
  isText,
  optional,
  readBase,
  readList,
  type Tally,
} from './draft-members';
import type { InterfaceDeclaration, OperationDeclaration } from './interfaces';

/** O id que uma lista de referências guarda; o vazio e o que não é texto não se leem. */
export function readRef(value: unknown): string | null {
  return isText(value) && value !== '' ? value : null;
}

function readOperation(
  value: unknown,
  tally: Tally,
): OperationDeclaration | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null) {
    return null;
  }
  const { name, inMessageRef } = value;
  if (!isText(name) || !isText(inMessageRef)) {
    return null;
  }
  return compact({
    ...base,
    name,
    inMessageRef,
    outMessageRef: optional({
      record: value,
      member: 'outMessageRef',
      isValid: isText,
      tally,
    }),
    errorRefs: readList({ value: value.errorRefs, read: readRef, tally }),
    implementationRef: optional({
      record: value,
      member: 'implementationRef',
      isValid: isText,
      tally,
    }),
  });
}

export function readInterface(
  value: unknown,
  tally: Tally,
): InterfaceDeclaration | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null || !isText(value.name)) {
    return null;
  }
  const { operations } = value;
  return compact({
    ...base,
    name: value.name,
    operations: readList({ value: operations, read: readOperation, tally }),
    implementationRef: optional({
      record: value,
      member: 'implementationRef',
      isValid: isText,
      tally,
    }),
  });
}
