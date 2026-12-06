import { defineConfig } from 'vitest/config';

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
      // NOTE: cobertura só quando pedida (VITEST_COVERAGE=1 ou `--coverage`);
      // a variável entra no hash do Nx via targetDefaults.test.inputs.
      enabled: process.env.VITEST_COVERAGE === '1',
      // WHY: sem `include`, o v8 só reporta os arquivos que algum teste carregou.
      include: ['src/**/*.ts'],
      exclude: ['src/**/*.spec.ts'],
      // WHY: a meta do projeto é cobertura acima de 90% em linhas e ramos.
      thresholds: { lines: 90.01, branches: 90.01 },
    },
  },
}));
