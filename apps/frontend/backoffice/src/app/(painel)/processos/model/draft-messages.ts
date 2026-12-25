import { isRecord } from '@/shared/process/stored-values';

import type { MessageDeclaration } from './declarations';
import { compact, isText, optional, type Tally } from './draft-members';
import { readDeclared } from './draft-named-declaration';

export function readMessage(
  value: unknown,
  tally: Tally,
): MessageDeclaration | null {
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
