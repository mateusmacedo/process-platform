import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it, vi } from 'vitest';

import { checkGatewayRoutes, runCli } from './check-gateway-routes.mjs';

const REPOSITORY = join(dirname(fileURLToPath(import.meta.url)), '../..');
const SERVERLESS = 'apps/backend/run/serverless.yml';

const httpApi = (method, path) => ({ httpApi: { method, path } });

function repoWith({ service = 'run', paths, events }) {
  const root = mkdtempSync(join(tmpdir(), 'check-gateway-routes-'));
  const folder = join(root, 'apps/backend', service);
  mkdirSync(join(folder, 'openapi'), { recursive: true });
  writeFileSync(
    join(folder, 'openapi/openapi.yaml'),
    JSON.stringify({ paths }),
  );
  writeFileSync(
    join(folder, 'serverless.yml'),
    JSON.stringify({ functions: { handler: { events } } }),
  );
  return root;
}

const PATHS = { '/things': { get: {}, post: {} } };

describe('checkGatewayRoutes', () => {
  it('accepts a service whose routes are all events', () => {
    const root = repoWith({
      paths: PATHS,
      events: [
        httpApi('get', '/health'),
        httpApi('get', '/things'),
        httpApi('POST', '/things'),
      ],
    });

    expect(checkGatewayRoutes({ root })).toEqual({ errors: [], scanned: 1 });
  });

  it('refuses the route the gateway does not know', () => {
    const root = repoWith({
      paths: PATHS,
      events: [httpApi('get', '/things'), { sqs: { arn: 'queue' } }],
    });

    expect(checkGatewayRoutes({ root }).errors).toEqual([
      `${SERVERLESS}: POST /things está no contrato e falta nos eventos do gateway`,
    ]);
  });

  it('skips the service that a container serves', () => {
    const root = repoWith({
      service: 'backoffice-bff',
      paths: PATHS,
      events: [],
    });

    expect(checkGatewayRoutes({ root }).scanned).toBe(0);
  });

  it('refuses a repository without services', () => {
    const root = mkdtempSync(join(tmpdir(), 'check-gateway-routes-'));

    expect(checkGatewayRoutes({ root }).errors).toHaveLength(1);
  });

  it('accepts the services of this repository', () => {
    const { errors, scanned } = checkGatewayRoutes({ root: REPOSITORY });

    expect(errors).toEqual([]);
    expect(scanned).toBeGreaterThan(0);
  });

  it('fails the command when a route is missing', () => {
    const root = repoWith({ paths: PATHS, events: [] });

    expect(runCli({ root, log: vi.fn(), logError: vi.fn() })).toBe(1);
  });
});
