import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it, vi } from 'vitest';

import { checkIfMatch, runCli } from './check-if-match.mjs';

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
const ASSIGNMENTS = '/v1/workspaces/{workspaceId}/tasks/{taskId}/assignments';

const revision = { name: 'If-Match', in: 'header' };

const contractFile = (service) =>
  `apps/backend/${service}/openapi/openapi.yaml`;

// NOTE: JSON é YAML válido, e dispensa indentar contrato à mão.
const contract = (paths, extra = {}) =>
  JSON.stringify({ openapi: '3.1.0', paths, ...extra });

const conditional = contract({
  '/things': { put: { parameters: [revision] } },
});

function newRepo(files = {}) {
  const root = mkdtempSync(join(tmpdir(), 'check-if-match-'));
  const contracts = Object.fromEntries(
    SERVICES.map((service) => [contractFile(service), conditional]),
  );
  for (const [file, content] of Object.entries({ ...contracts, ...files })) {
    if (content === null) continue;
    mkdirSync(dirname(join(root, file)), { recursive: true });
    writeFileSync(join(root, file), content);
  }
  return root;
}

const errorsIn = (files, changingPosts = {}) =>
  checkIfMatch({ root: newRepo(files), changingPosts }).errors;

const boardWith = (paths, extra) => ({
  [contractFile('board')]: contract(paths, extra),
});

describe('checkIfMatch', () => {
  it('accepts change routes that declare the header', () => {
    expect(errorsIn({})).toEqual([]);
  });

  it.each(['put', 'patch', 'delete'])(
    'refuses a new %s route without the header',
    (method) => {
      const errors = errorsIn(boardWith({ '/new': { [method]: {} } }));

      expect(errors).toEqual([
        expect.stringContaining(`${method.toUpperCase()} /new`),
      ]);
    },
  );

  it('ignores reads and the posts that create', () => {
    const paths = { '/things': { get: {}, post: {} } };

    expect(errorsIn(boardWith(paths))).toEqual([]);
  });

  it('refuses a listed post without the header', () => {
    const files = boardWith({ '/move': { post: {} } });

    expect(errorsIn(files, { board: ['/move'] })).toEqual([
      expect.stringContaining('POST /move'),
    ]);
  });

  it.each([
    ['outside the header', { ...revision, in: 'query' }],
    ['with another name', { name: 'If-None-Match', in: 'header' }],
  ])('refuses a parameter that is %s', (_, parameter) => {
    const paths = { '/new': { put: { parameters: [parameter] } } };

    expect(errorsIn(boardWith(paths))).toHaveLength(1);
  });

  it('follows a reference to the parameter and reads the path level', () => {
    const paths = {
      '/by-ref': {
        put: { parameters: [{ $ref: '#/components/parameters/Read' }] },
      },
      '/by-path': { parameters: [revision], delete: {} },
    };
    const extra = { components: { parameters: { Read: revision } } };

    expect(errorsIn(boardWith(paths, extra))).toEqual([]);
  });

  it('refuses a reference that leads nowhere', () => {
    const paths = {
      '/new': {
        put: { parameters: [{ $ref: '#/components/parameters/Gone' }] },
      },
    };

    expect(errorsIn(boardWith(paths))).toHaveLength(1);
  });

  it('accepts an exemption with its reason', () => {
    const paths = {
      '/set': { put: { 'x-revision-exempt': 'Só põe um elemento' } },
    };

    expect(errorsIn(boardWith(paths))).toEqual([]);
  });

  it.each(['', '  ', true, null])(
    'refuses the exemption reason %j',
    (reason) => {
      const paths = { '/set': { put: { 'x-revision-exempt': reason } } };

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
  ])('refuses a contract that %s', (_, content) => {
    const errors = errorsIn({ [contractFile('board')]: content });

    expect(errors).toEqual([expect.stringContaining(contractFile('board'))]);
  });

  it('checks a service that appears later', () => {
    const errors = errorsIn({
      [contractFile('reporting')]: contract({ '/new': { put: {} } }),
    });

    expect(errors).toEqual([expect.stringContaining('reporting')]);
  });

  it('leaves the BFF out', () => {
    const errors = errorsIn({
      [contractFile('backoffice-bff')]: contract({ '/auth': { delete: {} } }),
    });

    expect(errors).toEqual([]);
  });

  it('refuses a listed post that no longer exists', () => {
    const errors = errorsIn({}, { task: [ASSIGNMENTS] });

    expect(errors).toEqual([expect.stringContaining(ASSIGNMENTS)]);
  });

  it('refuses a listed post of a service without contract', () => {
    const errors = errorsIn({}, { ghost: ['/new'] });

    expect(errors).toEqual([expect.stringContaining('ghost')]);
  });
});

describe('the repository', () => {
  it('passes the check', () => {
    expect(checkIfMatch({ root: REPOSITORY }).errors).toEqual([]);
  });

  it('exits with the result of the check', () => {
    const log = vi.fn();
    const logError = vi.fn();
    const failing = newRepo(boardWith({ '/new': { put: {} } }));

    expect(runCli({ root: REPOSITORY, log, logError })).toBe(0);
    expect(runCli({ root: failing, changingPosts: {}, log, logError })).toBe(1);
    expect(logError).toHaveBeenCalled();
  });
});
