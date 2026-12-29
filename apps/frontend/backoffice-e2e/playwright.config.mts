import { getReadyUrl, workspaceRoot } from '@nx/devkit';
import { nxE2EPreset } from '@nx/playwright/preset';
import { defineConfig, devices } from '@playwright/test';

const isCI = !!process.env.CI;
// WHY: por padrão só o Chromium, que é o mais barato; E2E_ALL_BROWSERS=1 liga
// firefox e webkit (release e `pnpm e2e:full`). A variável entra no hash do Nx.
const allBrowsers = process.env.E2E_ALL_BROWSERS === '1';
// getReadyUrl moves the address to the port the server task reported.
const webServerAddress = getReadyUrl('http://localhost:3000');
// WHY: na máquina, o e2e usa o painel que roda no Floci (ADR 0050), pelo nome da
// borda, que responde com ela ou sem ela, e com o certificado autoassinado, e
// não sobe servidor no host; os simulados do BFF e dos serviços seguem no navegador. No
// CI, sem Floci, a imagem de produção do painel sobe no runner: é a única vez que
// a esteira o constrói, e o e2e prova o que vai para produção.
const LOCAL_PANEL_URL = 'https://backoffice.localhost:3000';

// For CI, you may want to set BASE_URL to the deployed application.
const baseURL =
  process.env.BASE_URL || (isCI ? webServerAddress : LOCAL_PANEL_URL);
// WHY: no CI o painel é construído antes de subir, e o padrão de
// 60 s do Playwright não cobre o build.
const WEB_SERVER_TIMEOUT_MS = 5 * 60 * 1000;
// WHY: na máquina, um worker por vez, para o e2e não disputar CPU e memória com o
// resto do trabalho; no CI o runner de 4 CPUs é só dele, e cada teste simula o
// próprio estado no navegador.
const WORKERS = isCI ? 3 : 1;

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
    ignoreHTTPSErrors: !isCI,
    trace: 'on-first-retry',
  },
  webServer: isCI
    ? {
        command:
          'pnpm exec nx docker:build backoffice && bash apps/frontend/backoffice/scripts/start-image.sh',
        url: webServerAddress,
        reuseExistingServer: true,
        cwd: workspaceRoot,
        timeout: WEB_SERVER_TIMEOUT_MS,
        gracefulShutdown: { signal: 'SIGTERM', timeout: 10_000 },
      }
    : undefined,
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
