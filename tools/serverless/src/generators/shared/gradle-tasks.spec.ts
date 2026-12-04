import { chmodSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { logger } from '@nx/devkit';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { gradleTasks } from './gradle-tasks.js';

// NOTE: o wrapper falso grava cada chamada numa linha e falha na chamada cujo
// número está em FAKE_GRADLE_FAIL_AT.
const FAKE_GRADLEW = `#!/bin/sh
printf '%s|%s\\n' "$PWD" "$*" >> "$FAKE_GRADLE_RECORD"
calls=$(wc -l < "$FAKE_GRADLE_RECORD")
if [ "$calls" -eq "\${FAKE_GRADLE_FAIL_AT:-0}" ]; then
  exit 1
fi
exit 0
`;

function tempDir(prefix: string): string {
  return mkdtempSync(join(tmpdir(), prefix));
}

function workspaceWithWrapper(): string {
  const workspaceRoot = tempDir('nx-serverless-gradle-workspace-');
  const wrapper = join(workspaceRoot, 'gradlew');
  writeFileSync(wrapper, FAKE_GRADLEW);
  chmodSync(wrapper, 0o755);
  return workspaceRoot;
}

const INVOCATIONS = [
  [':demo:spotlessApply'],
  [':demo:resolveAndLockAll', '--write-locks'],
  [':demo:resolveAndLockAll', '-Pruntime=container', '--write-locks'],
];

function recordedCalls(record: string): string[] {
  return readFileSync(record, 'utf-8').trim().split('\n');
}

describe('gradleTasks', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
  });

  it('roda cada execução pelo wrapper da raiz, na ordem recebida', () => {
    const workspaceRoot = workspaceWithWrapper();
    const record = join(tempDir('nx-serverless-gradle-record-'), 'record');
    vi.stubEnv('FAKE_GRADLE_RECORD', record);
    const warn = vi.spyOn(logger, 'warn').mockImplementation(() => undefined);

    gradleTasks({
      workspaceRoot,
      projectName: 'demo',
      invocations: INVOCATIONS,
    })();

    expect(recordedCalls(record)).toEqual([
      `${workspaceRoot}|:demo:spotlessApply --console=plain`,
      `${workspaceRoot}|:demo:resolveAndLockAll --write-locks --console=plain`,
      `${workspaceRoot}|:demo:resolveAndLockAll -Pruntime=container --write-locks --console=plain`,
    ]);
    expect(warn).not.toHaveBeenCalled();
  });

  it('avisa quando o wrapper do Gradle não existe', () => {
    const workspaceRoot = tempDir('nx-serverless-gradle-empty-');
    const warn = vi.spyOn(logger, 'warn').mockImplementation(() => undefined);

    gradleTasks({
      workspaceRoot,
      projectName: 'demo',
      invocations: INVOCATIONS,
    })();

    expect(warn).toHaveBeenCalledWith(
      expect.stringContaining(join(workspaceRoot, 'gradlew')),
    );
    expect(warn).toHaveBeenCalledWith(expect.stringContaining('"demo"'));
  });

  it('avisa qual comando falhou e não roda os seguintes', () => {
    const workspaceRoot = workspaceWithWrapper();
    const record = join(tempDir('nx-serverless-gradle-record-'), 'record');
    vi.stubEnv('FAKE_GRADLE_RECORD', record);
    vi.stubEnv('FAKE_GRADLE_FAIL_AT', '2');
    const warn = vi.spyOn(logger, 'warn').mockImplementation(() => undefined);

    gradleTasks({
      workspaceRoot,
      projectName: 'demo',
      invocations: INVOCATIONS,
    })();

    expect(recordedCalls(record)).toHaveLength(2);
    expect(warn).toHaveBeenCalledOnce();
    expect(warn).toHaveBeenCalledWith(
      expect.stringContaining(
        './gradlew :demo:resolveAndLockAll --write-locks',
      ),
    );
  });
});
