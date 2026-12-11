import { describe, expect, it } from 'vitest';

import {
  componentGradleInvocations,
  serviceGradleInvocations,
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

describe('componentGradleInvocations', () => {
  it('formata e grava o lock só da aplicação, que tem um runtime só', () => {
    expect(componentGradleInvocations('board-consumer')).toEqual([
      [':board-consumer:spotlessApply'],
      [':board-consumer:resolveAndLockAll', '--write-locks'],
    ]);
  });
});
