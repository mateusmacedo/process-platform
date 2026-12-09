import { createHash } from 'node:crypto';

import {
  FIXED_TIME,
  type JsonObject,
  type StoredRevision,
  type StoredVersion,
} from './records';

export interface VersionSeed {
  readonly document: JsonObject;
  /** `false` tira a versão de novos inícios; o padrão é ativa. */
  readonly active?: boolean;
}

export function hashOf(document: JsonObject): string {
  return createHash('sha256').update(JSON.stringify(document)).digest('hex');
}

export function revisionOf({
  number,
  author,
  document,
}: {
  readonly number: number;
  readonly author: string;
  readonly document: JsonObject;
}): StoredRevision {
  return {
    id: `r-${number}`,
    number,
    author,
    at: FIXED_TIME,
    hash: hashOf(document),
  };
}

export function versionOf({
  number,
  seed,
  author,
}: {
  readonly number: number;
  readonly seed: VersionSeed;
  readonly author: string;
}): StoredVersion {
  return {
    number,
    hash: hashOf(seed.document),
    sourceRevision: `r-${number}`,
    author,
    at: FIXED_TIME,
    active: seed.active ?? true,
    document: seed.document,
  };
}

export function sameName(left: string, right: string): boolean {
  return left.trim().toLowerCase() === right.trim().toLowerCase();
}
