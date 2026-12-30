import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it, vi } from 'vitest';

import { checkIdempotency, runCli } from './check-idempotency.mjs';

const REPOSITORY = join(dirname(fileURLToPath(import.meta.url)), '../..');
const SERVICES = [
  'access',
  'assistance',
  'board',
  'integration',
  'process',
  'run',
  'task',
];

const key = { name: 'Idempotency-Key', in: 'header', required: true };

const contractFile = (service) =>
  `apps/backend/${service}/openapi/openapi.yaml`;

// NOTE: JSON é YAML válido, e dispensa indentar contrato à mão.
const contract = (paths, extra = {}) =>
  JSON.stringify({ openapi: '3.1.0', paths, ...extra });

const keyed = contract({ '/things': { post: { parameters: [key] } } });

function newRepo(files = {}) {
  const root = mkdtempSync(join(tmpdir(), 'check-idempotency-'));
  const contracts = Object.fromEntries(
    SERVICES.map((service) => [contractFile(service), keyed]),
  );
  for (const [file, content] of Object.entries({ ...contracts, ...files })) {
    if (content === null) continue;
    mkdirSync(dirname(join(root, file)), { recursive: true });
    writeFileSync(join(root, file), content);
  }
  return root;
}

const errorsIn = (files, pending = {}) =>
  checkIdempotency({ root: newRepo(files), pending }).errors;

const boardWith = (paths, extra) => ({
  [contractFile('board')]: contract(paths, extra),
});

describe('checkIdempotency', () => {
  it('accepts write routes that require the key', () => {
    expect(errorsIn({})).toEqual([]);
  });

  it.each(['post', 'put', 'patch', 'delete'])(
    'refuses a new %s route without the key',
    (method) => {
      const errors = errorsIn(boardWith({ '/new': { [method]: {} } }));

      expect(errors).toEqual([
        expect.stringContaining(`${method.toUpperCase()} /new`),
      ]);
    },
  );

  it('ignores read routes', () => {
    const paths = {
      '/things': { get: {}, post: { parameters: [key] } },
    };

    expect(errorsIn(boardWith(paths))).toEqual([]);
  });

  it.each([
    ['optional', { ...key, required: false }],
    ['without required', { name: key.name, in: 'header' }],
    ['outside the header', { ...key, in: 'query' }],
  ])('refuses a key that is %s', (_, parameter) => {
    const paths = { '/new': { post: { parameters: [parameter] } } };

    expect(errorsIn(boardWith(paths))).toHaveLength(1);
  });

  it('refuses a key that is only mentioned in the description', () => {
    const paths = { '/new': { post: { description: 'Idempotency-Key' } } };

    expect(errorsIn(boardWith(paths))).toHaveLength(1);
  });

  it('follows a reference to the parameter and reads the path level', () => {
    const paths = {
      '/by-ref': {
        post: { parameters: [{ $ref: '#/components/parameters/Key' }] },
      },
      '/by-path': { parameters: [key], put: {} },
    };
    const extra = { components: { parameters: { Key: key } } };

    expect(errorsIn(boardWith(paths, extra))).toEqual([]);
  });

  it('refuses a reference that leads nowhere', () => {
    const paths = {
      '/new': {
        post: { parameters: [{ $ref: '#/components/parameters/Gone' }] },
      },
    };

    expect(errorsIn(boardWith(paths))).toHaveLength(1);
  });

  it('accepts an exemption with its reason', () => {
    const paths = {
      '/calc': { post: { 'x-idempotency-exempt': 'Só calcula' } },
    };

    expect(errorsIn(boardWith(paths))).toEqual([]);
  });

  it.each(['', '  ', true, null])(
    'refuses the exemption reason %j',
    (reason) => {
      const paths = { '/calc': { post: { 'x-idempotency-exempt': reason } } };

      expect(errorsIn(boardWith(paths))).toEqual([
        expect.stringContaining('motivo'),
      ]);
    },
  );

  it.each(SERVICES)('refuses when the contract of %s is gone', (service) => {
    const errors = errorsIn({ [contractFile(service)]: null });

    expect(errors).toEqual([expect.stringContaining(contractFile(service))]);
  });

  it.each([
    ['is not YAML', 'paths: [unclosed'],
    ['has no paths', 'openapi: 3.1.0'],
    ['has no write route', contract({ '/things': { get: {} } })],
  ])('refuses a contract that %s', (_, content) => {
    const errors = errorsIn({ [contractFile('board')]: content });

    expect(errors).toEqual([expect.stringContaining(contractFile('board'))]);
  });

  it('checks a service that appears later', () => {
    const errors = errorsIn({
      [contractFile('reporting')]: contract({ '/new': { post: {} } }),
    });

    expect(errors).toEqual([expect.stringContaining('reporting')]);
  });

  it('leaves the BFF out', () => {
    const errors = errorsIn({
      [contractFile('backoffice-bff')]: contract({ '/auth': { post: {} } }),
    });

    expect(errors).toEqual([]);
  });

  it('accepts a pending route', () => {
    const files = boardWith({ '/new': { post: {} } });
    const pending = { board: { 'POST /new': '#325' } };

    expect(errorsIn(files, pending)).toEqual([]);
  });

  it('refuses a pending route without a reason', () => {
    const files = boardWith({ '/new': { post: {} } });
    const pending = { board: { 'POST /new': '' } };

    expect(errorsIn(files, pending)).toEqual([
      expect.stringContaining('motivo'),
    ]);
  });

  it.each([
    ['now requires the key', 'POST /things'],
    ['no longer exists', 'POST /gone'],
  ])('refuses a pending route that %s', (_, route) => {
    const errors = errorsIn({}, { board: { [route]: '#325' } });

    expect(errors).toEqual([expect.stringContaining(route)]);
  });

  it('refuses a pending list of a service without contract', () => {
    const errors = errorsIn({}, { ghost: { 'POST /new': '#325' } });

    expect(errors).toEqual([expect.stringContaining('ghost')]);
  });
});

describe('the repository', () => {
  it('passes the check', () => {
    expect(checkIdempotency({ root: REPOSITORY }).errors).toEqual([]);
  });

  it('exits with the result of the check', () => {
    const log = vi.fn();
    const logError = vi.fn();
    const failing = newRepo(boardWith({ '/new': { post: {} } }));

    expect(runCli({ root: REPOSITORY, log, logError })).toBe(0);
    expect(runCli({ root: failing, pending: {}, log, logError })).toBe(1);
    expect(logError).toHaveBeenCalled();
  });
});
