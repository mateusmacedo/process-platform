import { defineConfig } from 'vitest/config';

// NOTE: cobertura só quando pedida (VITEST_COVERAGE=1 ou `--coverage`);
// a variável entra no hash do Nx via targetDefaults.test.inputs.
const COVERAGE_REQUESTED = process.env.VITEST_COVERAGE === '1';

// WHY: sem `include`, o v8 só reporta os arquivos que algum teste carregou.
const COVERED_SOURCES = ['src/**/*.ts'];

// WHY: a meta do projeto é cobertura acima de 90% em linhas e ramos.
const COVERAGE_THRESHOLDS = { lines: 90.01, branches: 90.01 };

export default defineConfig(() => ({
  root: import.meta.dirname,
  cacheDir: '../../node_modules/.vite/packages/contracts',
  test: {
    name: 'contracts',
    watch: false,
    environment: 'node',
    include: ['src/**/*.spec.ts'],
    reporters: ['default'],
    coverage: {
      reportsDirectory: './test-output/vitest/coverage',
      provider: 'v8' as const,
      reporter: ['text-summary', 'lcov'],
      enabled: COVERAGE_REQUESTED,
      include: COVERED_SOURCES,
      exclude: ['src/**/*.spec.ts'],
      thresholds: COVERAGE_THRESHOLDS,
    },
  },
}));
