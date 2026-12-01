import { test as base, type Page } from '@playwright/test';

import { MOCK_ADDRESS } from './mock-address';
import { relayPanelApi } from './panel-api-relay';

/** O corpo de `GET /auth/session` do BFF, no formato que o painel lê. */
export interface BffSessionBody {
  readonly user: { readonly displayName: string };
  readonly platformAdmin: boolean;
  readonly workspaces: readonly {
    readonly id: string;
    readonly name: string;
    readonly permissions: readonly string[];
  }[];
}

/** A pessoa logada por padrão no e2e: administra a plataforma, então vê o menu inteiro. */
export const SIGNED_IN_ADMIN: BffSessionBody = {
  user: { displayName: 'Usuário' },
  platformAdmin: true,
  workspaces: [{ id: 'ws-e2e', name: 'Espaço do e2e', permissions: [] }],
};

const SESSION_ROUTE = '**/auth/session';

/**
 * WHY: o `proxy.ts` do painel manda para `/entrar`, já no servidor, quem chega sem cookie de sessão. O nome é o que o
 * BFF grava sem o prefixo `__Host-`; o valor não significa nada, porque o painel só confere a presença.
 */
const SESSION_COOKIE = 'bo_refresh';
const SESSION_COOKIE_VALUE = 'e2e';

export interface SessionFixtures {
  /**
   * Troca a pessoa logada nas próximas leituras da sessão, ou `null` para ninguém logado (401 e sem o cookie de
   * sessão).
   */
  readonly signIn: (body: BffSessionBody | null) => Promise<void>;
  /** O repasse de `/panel-api/*` ao mock, no papel do BFF; liga sozinho em todo teste. */
  readonly panelApiRelay: undefined;
}

interface SessionAnswer {
  readonly page: Page;
  readonly baseURL: string | undefined;
  readonly body: BffSessionBody | null;
}

async function placeSessionCookie({
  page,
  baseURL,
  body,
}: SessionAnswer): Promise<void> {
  const context = page.context();
  if (body === null) {
    await context.clearCookies({ name: SESSION_COOKIE });
    return;
  }
  if (!baseURL) {
    throw new Error('O e2e precisa do baseURL para gravar o cookie de sessão.');
  }
  await context.addCookies([
    { name: SESSION_COOKIE, value: SESSION_COOKIE_VALUE, url: baseURL },
  ]);
}

async function answerSession(answer: SessionAnswer): Promise<void> {
  const { page, body } = answer;
  await placeSessionCookie(answer);
  await page.unroute(SESSION_ROUTE);
  await page.route(SESSION_ROUTE, (route) => {
    if (body === null) {
      return route.fulfill({ status: 401, json: { code: 'unauthenticated' } });
    }
    return route.fulfill({ status: 200, json: body });
  });
}

/**
 * WHY: no fim do teste, uma chamada que o painel ainda fazia à API fica no meio do repasse ao mock; sem soltar as
 * rotas antes de a página fechar, o Playwright acusa o repasse interrompido como erro do teste.
 */
async function stopRoutes(page: Page): Promise<void> {
  await page.unrouteAll({ behavior: 'ignoreErrors' });
}

/**
 * WHY: o painel não abre sem login, e o CI não tem Floci; o BFF é simulado no navegador, com a pessoa de
 * `SIGNED_IN_ADMIN` já logada (e o cookie de sessão gravado) antes de a página carregar e a API do painel repassada
 * ao mock.
 */
export const test = base.extend<SessionFixtures>({
  signIn: [
    async ({ page, baseURL }, use) => {
      await answerSession({ page, baseURL, body: SIGNED_IN_ADMIN });
      await use((body) => answerSession({ page, baseURL, body }));
    },
    { auto: true },
  ],
  panelApiRelay: [
    async ({ page }, use) => {
      await relayPanelApi({ page, apiUrl: MOCK_ADDRESS.apiUrl });
      await use(undefined);
      await stopRoutes(page);
    },
    { auto: true },
  ],
});
