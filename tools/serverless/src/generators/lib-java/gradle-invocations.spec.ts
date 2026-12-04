import { describe, expect, it } from 'vitest';

import { libGradleInvocations } from './gradle-invocations.js';

describe('libGradleInvocations', () => {
  it('formata o código e grava o lock da lib', () => {
    expect(libGradleInvocations('rest-errors')).toEqual([
      [':rest-errors:spotlessApply'],
      [':rest-errors:resolveAndLockAll', '--write-locks'],
    ]);
  });
});
