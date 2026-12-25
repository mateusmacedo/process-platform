import type { ErrorDeclaration } from './declarations';
import type { Tally } from './draft-members';
import { readDeclared } from './draft-named-declaration';

export function readError(
  value: unknown,
  tally: Tally,
): ErrorDeclaration | null {
  return readDeclared({ value, tally, codeMember: 'errorCode' });
}
