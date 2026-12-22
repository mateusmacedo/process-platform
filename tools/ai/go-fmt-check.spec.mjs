import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, renameSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

import { envWithoutRepositoryVars } from './check-instructions.mjs';

const SCRIPT = join(
  dirname(fileURLToPath(import.meta.url)),
  '..',
  'go-fmt-check.sh',
);
const ENV = envWithoutRepositoryVars('git');
const FORMATTED = 'package a\n';
const UNFORMATTED = 'package a\n\nfunc F( ) {\n}\n';

function newRepo(files = {}) {
  const root = mkdtempSync(join(tmpdir(), 'go-fmt-check-'));
  spawnSync('git', ['init', '-q'], { cwd: root, env: ENV });
  for (const [file, content] of Object.entries(files)) {
    mkdirSync(dirname(join(root, file)), { recursive: true });
    writeFileSync(join(root, file), content);
  }
  return root;
}

const stage = (root) =>
  spawnSync('git', ['add', '-A'], { cwd: root, env: ENV });

const check = (directory) =>
  spawnSync('bash', [SCRIPT, directory], { encoding: 'utf8', env: ENV });

describe('go-fmt-check.sh', () => {
  it('passes when every Go file is formatted', () => {
    const root = newRepo({ 'a.go': FORMATTED, 'pkg/b.go': FORMATTED });

    const result = check(root);

    expect(result.status).toBe(0);
    expect(result.stderr).toBe('');
  });

  it('passes when the directory has no Go file', () => {
    const root = newRepo({ 'README.md': '# Sem Go\n' });

    expect(check(root).status).toBe(0);
  });

  it('fails and lists the file outside gofmt, tracked or not', () => {
    const root = newRepo({ 'a.go': FORMATTED, 'pkg/bad.go': UNFORMATTED });

    const untracked = check(root);
    stage(root);
    const tracked = check(root);

    for (const result of [untracked, tracked]) {
      expect(result.status).toBe(1);
      expect(result.stderr).toContain('pkg/bad.go');
    }
  });

  it('ignores a file that is still in the index but gone from the disk', () => {
    const root = newRepo({ 'a.go': FORMATTED, 'gone.go': FORMATTED });
    stage(root);
    renameSync(join(root, 'gone.go'), join(root, 'gone.go.moved'));

    const result = check(root);

    expect(result.status).toBe(0);
    expect(result.stderr).toBe('');
  });

  it('still lists the file outside gofmt when another one is gone from the disk', () => {
    const root = newRepo({ 'gone.go': FORMATTED, 'bad.go': UNFORMATTED });
    stage(root);
    renameSync(join(root, 'gone.go'), join(root, 'gone.go.moved'));

    const result = check(root);

    expect(result.status).toBe(1);
    expect(result.stderr).toContain('bad.go');
    expect(result.stderr).not.toContain('gone.go');
  });
});
