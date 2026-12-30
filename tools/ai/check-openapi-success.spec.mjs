import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it, vi } from 'vitest';

import { checkOpenApiSuccess, runCli } from './check-openapi-success.mjs';

const REPOSITORY = join(dirname(fileURLToPath(import.meta.url)), '../..');
const FILE = 'apps/backend/run/openapi/openapi.yaml';

const answers = (...statuses) => ({
  responses: Object.fromEntries(statuses.map((status) => [status, {}])),
});

function repoWith(paths) {
  const root = mkdtempSync(join(tmpdir(), 'check-openapi-success-'));
  mkdirSync(dirname(join(root, FILE)), { recursive: true });
  writeFileSync(join(root, FILE), JSON.stringify({ openapi: '3.1.0', paths }));
  return root;
}

const errorsOf = (paths) =>
  checkOpenApiSuccess({ root: repoWith(paths) }).errors;

describe('checkOpenApiSuccess', () => {
  it.each(['200', '201', '202', '204', '302'])('accepts %s', (status) => {
    expect(errorsOf({ '/things': { get: answers(status, '503') } })).toEqual(
      [],
    );
  });

  it.each(['get', 'post', 'put', 'patch', 'delete'])(
    'refuses a %s that only declares failures',
    (method) => {
      expect(
        errorsOf({ '/things': { [method]: answers('400', '503') } }),
      ).toEqual([
        `${FILE}: ${method.toUpperCase()} /things não declara a resposta de sucesso`,
      ]);
    },
  );

  it('refuses an operation without responses', () => {
    expect(errorsOf({ '/things': { get: {} } })).toHaveLength(1);
  });

  it('refuses a repository without contracts', () => {
    const root = mkdtempSync(join(tmpdir(), 'check-openapi-success-'));

    expect(checkOpenApiSuccess({ root }).errors).toHaveLength(1);
  });

  it('accepts the contracts of this repository', () => {
    const { errors, scanned } = checkOpenApiSuccess({ root: REPOSITORY });

    expect(errors).toEqual([]);
    expect(scanned).toBeGreaterThan(0);
  });

  it('fails the command when a contract is refused', () => {
    const root = repoWith({ '/things': { get: answers('503') } });

    expect(runCli({ root, log: vi.fn(), logError: vi.fn() })).toBe(1);
  });
});
