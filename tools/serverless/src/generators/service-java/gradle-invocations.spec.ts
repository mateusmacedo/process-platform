import { describe, expect, it } from 'vitest';

import {
  serviceGradleInvocations,
  streamGradleInvocations,
} from './gradle-invocations.js';

describe('serviceGradleInvocations', () => {
  it('formata o código e grava os locks dos dois runtimes', () => {
    expect(serviceGradleInvocations('access')).toEqual([
      [':access:spotlessApply', ':access-core:spotlessApply'],
      [
        ':access:resolveAndLockAll',
        ':access-core:resolveAndLockAll',
        '--write-locks',
      ],
      [':access:resolveAndLockAll', '-Pruntime=container', '--write-locks'],
    ]);
  });
});

describe('streamGradleInvocations', () => {
  it('formata e grava o lock só do consumidor, que roda só na Lambda', () => {
    expect(streamGradleInvocations('board-consumer')).toEqual([
      [':board-consumer:spotlessApply'],
      [':board-consumer:resolveAndLockAll', '--write-locks'],
    ]);
  });
});
