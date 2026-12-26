import { isRecord } from '@/shared/process/stored-values';

import type { ItemDefinition, ItemKind } from './declarations';
import {
  compact,
  isFlag,
  optional,
  readBase,
  type Tally,
} from './draft-members';
import { readItemStructure } from './item-structure-reading';

function isKind(value: unknown): value is ItemKind {
  return value === 'information' || value === 'physical';
}

export function readItem(value: unknown, tally: Tally): ItemDefinition | null {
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
    structure: readItemStructure(value.structure, tally),
  });
}
