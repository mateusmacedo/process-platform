import { join } from 'node:path';
import { getReadyUrl, workspaceRoot } from '@nx/devkit';
import { nxE2EPreset } from '@nx/playwright/preset';
import { defineConfig, devices } from '@playwright/test';

const isCI = !!process.env.CI;
// WHY: por padrão só o Chromium, que é o mais barato; E2E_ALL_BROWSERS=1 liga
// firefox e webkit (release e `pnpm e2e:full`). A variável entra no hash do Nx.
const allBrowsers = process.env.E2E_ALL_BROWSERS === '1';
// getReadyUrl moves the address to the port the server task reported.
const webServerAddress = getReadyUrl(
  isCI ? 'http://localhost:3000' : 'http://127.0.0.1:3000',
);

// For CI, you may want to set BASE_URL to the deployed application.
const baseURL = process.env.BASE_URL || webServerAddress;
// WHY: no CI o `backoffice:start` constrói o painel antes de subir, e o padrão de
// 60 s do Playwright não cobre o build.
const WEB_SERVER_TIMEOUT_MS = 5 * 60 * 1000;
// WHY: um worker por vez, para o e2e não disputar CPU e memória com o resto do
// trabalho na mesma máquina e dar tempos comparáveis entre rodadas; aumente só
// depois de medir.
const WORKERS = 1;
// WHY: localmente o `next dev` sobe direto, sem o Nx no meio. O `nx run` abre o
// `next dev` num grupo de processos próprio, e o Playwright, que encerra só o
// grupo que ele criou, deixava o painel ocupando a porta 3000 depois da rodada.
const WEB_SERVER_COMMAND = isCI
  ? 'pnpm exec nx run backoffice:start'
  : 'node_modules/.bin/next dev';

/**
 * Read environment variables from file.
 * https://github.com/motdotla/dotenv
 */
// import 'dotenv/config';

/**
 * See https://playwright.dev/docs/test-configuration.
 *
 * Generated as a .mts file so Node forces ESM regardless of workspace
 * `type`. Playwright routes `.mts` through its ESM loader (dynamic import,
 * bypassing the pirates CJS-compile path), and Nx's native TS strip loads
 * `.mts` directly. Playwright's configLoader auto-discovers
 * `playwright.config.mts` via its extension list
 * (.ts/.js/.mts/.mjs/.cts/.cjs).
 */
export default defineConfig({
  ...nxE2EPreset(import.meta.dirname, { testDir: './src' }),
  workers: WORKERS,
  use: {
    baseURL,
    trace: 'on-first-retry',
  },
  webServer: {
    command: WEB_SERVER_COMMAND,
    url: webServerAddress,
    reuseExistingServer: true,
    cwd: isCI ? workspaceRoot : join(workspaceRoot, 'apps/frontend/backoffice'),
    timeout: WEB_SERVER_TIMEOUT_MS,
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
    ...(allBrowsers
      ? [
          {
            name: 'firefox',
            use: { ...devices['Desktop Firefox'] },
          },
          {
            name: 'webkit',
            use: { ...devices['Desktop Safari'] },
          },
        ]
      : []),
  ],
});
