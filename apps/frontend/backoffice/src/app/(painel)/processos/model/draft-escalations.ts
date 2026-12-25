import type { EscalationDeclaration } from './declarations';
import type { Tally } from './draft-members';
import { readDeclared } from './draft-named-declaration';

export function readEscalation(
  value: unknown,
  tally: Tally,
): EscalationDeclaration | null {
  return readDeclared({ value, tally, codeMember: 'escalationCode' });
}
