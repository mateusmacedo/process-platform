import type { SignalDeclaration } from './declarations';
import type { Tally } from './draft-members';
import { readDeclared } from './draft-named-declaration';

export function readSignal(
  value: unknown,
  tally: Tally,
): SignalDeclaration | null {
  return readDeclared({ value, tally });
}
