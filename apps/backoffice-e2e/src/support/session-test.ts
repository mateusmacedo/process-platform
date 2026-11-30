import { test as base, type Page } from '@playwright/test';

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

export interface SessionFixtures {
  /** Troca a pessoa logada nas próximas leituras da sessão, ou `null` para ninguém logado (401). */
  readonly signIn: (body: BffSessionBody | null) => Promise<void>;
}

async function answerSession(
  page: Page,
  body: BffSessionBody | null,
): Promise<void> {
  await page.unroute(SESSION_ROUTE);
  await page.route(SESSION_ROUTE, (route) => {
    if (body === null) {
      return route.fulfill({ status: 401, json: { code: 'unauthenticated' } });
    }
    return route.fulfill({ status: 200, json: body });
  });
}

/**
 * WHY: o painel não abre sem login, e o CI não tem Floci; o BFF é simulado no navegador, com a pessoa de
 * `SIGNED_IN_ADMIN` já logada antes de a página carregar.
 */
export const test = base.extend<SessionFixtures>({
  signIn: [
    async ({ page }, use) => {
      await answerSession(page, SIGNED_IN_ADMIN);
      await use((body) => answerSession(page, body));
    },
    { auto: true },
  ],
});
