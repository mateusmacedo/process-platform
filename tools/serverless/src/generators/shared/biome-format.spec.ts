import {
  chmodSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { logger } from '@nx/devkit';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { biomeFormatTask } from './biome-format.js';

const FAKE_BIOME = `#!/bin/sh
printf '%s|%s' "$PWD" "$*" > "$FAKE_BIOME_RECORD"
exit "\${FAKE_BIOME_EXIT:-0}"
`;

function tempDir(prefix: string): string {
  return mkdtempSync(join(tmpdir(), prefix));
}

function workspaceWithFakeBiome(): string {
  const workspaceRoot = tempDir('nx-serverless-biome-workspace-');
  const binDir = join(workspaceRoot, 'node_modules', '.bin');
  mkdirSync(binDir, { recursive: true });
  const biomePath = join(binDir, 'biome');
  writeFileSync(biomePath, FAKE_BIOME);
  chmodSync(biomePath, 0o755);
  return workspaceRoot;
}

describe('biomeFormatTask', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
  });

  it('formata a pasta do projeto com o Biome do workspace', () => {
    const workspaceRoot = workspaceWithFakeBiome();
    const record = join(tempDir('nx-serverless-biome-record-'), 'record');
    vi.stubEnv('FAKE_BIOME_RECORD', record);
    const warn = vi.spyOn(logger, 'warn').mockImplementation(() => undefined);

    biomeFormatTask({ workspaceRoot, projectRoot: 'apps/backend/a' })();

    expect(readFileSync(record, 'utf-8')).toBe(
      `${workspaceRoot}|format --write apps/backend/a`,
    );
    expect(warn).not.toHaveBeenCalled();
  });

  it('avisa quando o workspace não tem o Biome', () => {
    const workspaceRoot = tempDir('nx-serverless-biome-empty-');
    const warn = vi.spyOn(logger, 'warn').mockImplementation(() => undefined);

    biomeFormatTask({ workspaceRoot, projectRoot: 'apps/backend/a' })();

    expect(warn).toHaveBeenCalledWith(
      expect.stringContaining('apps/backend/a'),
    );
  });

  it('avisa quando o Biome falha', () => {
    const workspaceRoot = workspaceWithFakeBiome();
    const record = join(tempDir('nx-serverless-biome-record-'), 'record');
    vi.stubEnv('FAKE_BIOME_RECORD', record);
    vi.stubEnv('FAKE_BIOME_EXIT', '1');
    const warn = vi.spyOn(logger, 'warn').mockImplementation(() => undefined);

    biomeFormatTask({ workspaceRoot, projectRoot: 'apps/backend/a' })();

    expect(warn).toHaveBeenCalledWith(expect.stringContaining('pnpm format'));
  });
});
