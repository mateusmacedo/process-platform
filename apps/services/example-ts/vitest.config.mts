import { defineConfig } from 'vitest/config';

// NOTE: coverage.enabled só liga quando a cobertura é pedida
// (VITEST_COVERAGE=1 ou `--coverage`), como no backoffice; o release.yml e o
// check:full ligam pela variável.
//
// WHY: sem coverage.include, o v8 só reporta os arquivos que algum teste
// carregou e o que nenhum teste toca some do percentual, que o Sonar conta como
// 0%.
//
// WHY: coverage.thresholds fixa a meta do projeto: cobertura acima de 90% em
// linhas e ramos.
export default defineConfig(() => ({
  root: import.meta.dirname,
  cacheDir: '../../../node_modules/.vite/apps/services/example-ts',
  test: {
    name: 'example-ts',
    watch: false,
    environment: 'node',
    include: ['src/**/*.{test,spec}.ts'],
    reporters: ['default'],
    coverage: {
      reportsDirectory: './test-output/vitest/coverage',
      provider: 'v8' as const,
      enabled: process.env.VITEST_COVERAGE === '1',
      include: ['src/**/*.ts'],
      exclude: ['src/**/*.{test,spec}.ts', 'src/**/*.d.ts'],
      thresholds: { lines: 90.01, branches: 90.01 },
    },
  },
}));
