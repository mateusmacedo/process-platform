import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';

const SERVICE_ROOT = join(
  workspaceRoot,
  'apps',
  'frontend',
  'backoffice-e2e',
  'src',
  'support',
  'process-service',
);

/** O JSON de um arquivo desta pasta, pelo caminho relativo a ela. */
export function readJsonFile(path: string): unknown {
  return JSON.parse(readFileSync(join(SERVICE_ROOT, path), 'utf8'));
}
