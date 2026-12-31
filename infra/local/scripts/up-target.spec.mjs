import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { describe, expect, it } from 'vitest';

const { targets } = JSON.parse(
  readFileSync(join(import.meta.dirname, '..', 'project.json'), 'utf8'),
);

describe('alvo up do infra-local', () => {
  it('limpa as interfaces órfãs antes de subir o Floci', () => {
    const [first, second] = targets.up.options.commands;

    expect(first).toBe('node scripts/prune-task-interfaces.mjs');
    expect(second).toContain('docker compose up');
  });
});
