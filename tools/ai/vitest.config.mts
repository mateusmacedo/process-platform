import { defineConfig } from 'vitest/config';

// NOTE: cobertura só quando pedida (VITEST_COVERAGE=1 ou `--coverage`); a
// variável entra no hash do Nx via targetDefaults.test.inputs.
// WHY: a meta do projeto é cobertura acima de 90% em linhas e ramos.
export default defineConfig(() => ({
  root: import.meta.dirname,
  cacheDir: '../../node_modules/.vite/tools/ai',
  test: {
    name: 'ai-instructions',
    watch: false,
    environment: 'node',
    include: ['*.spec.mjs', 'github/*.spec.mjs', 'hooks/*.spec.mjs'],
    reporters: ['default'],
    coverage: {
      reportsDirectory: './test-output/vitest/coverage',
      provider: 'v8' as const,
      reporter: ['text-summary', 'lcov'],
      enabled: process.env.VITEST_COVERAGE === '1',
      include: [
        'check-instructions.mjs',
        'check-cli.mjs',
        'check-floci-only.mjs',
        'check-workspace-deletion.mjs',
        'check-idempotency.mjs',
        'check-if-match.mjs',
        'check-openapi-success.mjs',
        'check-gateway-routes.mjs',
        'check-legacy-name.mjs',
        'session-note.mjs',
        'github/*.mjs',
        'hooks/*.mjs',
      ],
      thresholds: { lines: 90.01, branches: 90.01 },
    },
  },
}));
