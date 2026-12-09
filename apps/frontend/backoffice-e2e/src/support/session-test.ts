import { test as base, type Page } from '@playwright/test';

import {
  baselineBoard,
  E2E_PERSON,
  OTHER_PERSON,
} from './board-service/baseline';
import { installBoardService } from './board-service/fake-board-service';
import { installWorkspaceDetails } from './board-service/workspace-details';
import { BoardWorld } from './board-service/world';
import { createScenarioSwitch, type ScenarioSwitch } from './mock-scenario';
import { initialProcess } from './process-documents';
import { installProcessService } from './process-service/fake-process-service';
import { ProcessWorld } from './process-service/world';

export interface BffSessionUser {
  readonly displayName: string;
  readonly personId?: string;
}

/** O corpo de `GET /auth/session` do BFF, no formato que o painel lê. */
export interface BffSessionBody {
  readonly user: BffSessionUser;
  readonly platformAdmin: boolean;
  readonly workspaces: readonly {
    readonly id: string;
    readonly name: string;
    readonly permissions: readonly string[];
  }[];
}

/** O workspace ativo do e2e, onde moram os quadros do `board` simulado. */
export const E2E_WORKSPACE = { id: 'ws-e2e', name: 'Espaço do e2e' };

/** As permissões do quadro no catálogo do `access`. */
export const BOARD_PERMISSIONS: readonly string[] = [
  'boards:read',
  'boards:create',
  'boards:update',
  'boards:delete',
];

/** As permissões de processo no catálogo do `access`. */
export const PROCESS_PERMISSIONS: readonly string[] = [
  'processes:read',
  'processes:create',
  'processes:update',
  'processes:publish',
];

/**
 * A pessoa logada por padrão no e2e: administra a plataforma, então vê o menu inteiro, e tem as permissões do quadro e
 * dos processos no workspace ativo.
 */
export const SIGNED_IN_ADMIN: BffSessionBody = {
  user: { displayName: E2E_PERSON.name, personId: E2E_PERSON.personId },
  platformAdmin: true,
  workspaces: [
    {
      ...E2E_WORKSPACE,
      permissions: [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
    },
  ],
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
  /**
   * O `process` simulado no navegador, já com o `process-1` da base do e2e: semeie e leia por ele. Liga sozinho em todo
   * teste, e o teste falha se a tela pedir ou o fake responder algo fora do OpenAPI do `process`.
   */
  readonly processes: ProcessWorld;
  /** Liga `slow`, `error` ou `unavailable` só nas chamadas da página do teste à API do painel (`board` e `process`). */
  readonly mockScenario: ScenarioSwitch;
  /**
   * O `board` simulado no navegador, já com o quadro principal da base: semeie e leia por ele. Liga sozinho em todo
   * teste, e o teste falha se a tela pedir ou o fake responder algo fora do OpenAPI do `board`.
   */
  readonly board: BoardWorld;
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
 * WHY: no fim do teste, uma chamada que o painel ainda fazia à API pode estar no meio da resposta atrasada do cenário
 * `slow`; sem soltar as rotas antes de a página fechar, o Playwright acusa a resposta interrompida como erro do teste.
 */
async function stopRoutes(page: Page): Promise<void> {
  await page.unrouteAll({ behavior: 'ignoreErrors' });
}

/**
 * WHY: o painel não abre sem login, e o CI não tem Floci; o BFF é simulado no navegador, com a pessoa de
 * `SIGNED_IN_ADMIN` já logada (e o cookie de sessão gravado) antes de a página carregar, e o `board` e o `process`
 * simulados em memória.
 */
export const test = base.extend<SessionFixtures>({
  signIn: [
    async ({ page, baseURL }, use) => {
      await answerSession({ page, baseURL, body: SIGNED_IN_ADMIN });
      await use((body) => answerSession({ page, baseURL, body }));
    },
    { auto: true },
  ],
  mockScenario: async ({ page }, use) => {
    await use(createScenarioSwitch(page));
  },
  processes: [
    async ({ page }, use) => {
      const world = new ProcessWorld({
        workspaceId: E2E_WORKSPACE.id,
        author: E2E_PERSON.name,
      });
      world.seed(initialProcess());
      const service = await installProcessService({ page, world });
      await use(world);
      await stopRoutes(page);
      if (service.violations.length > 0) {
        throw new Error(
          `Fora do contrato do process:\n${service.violations.join('\n')}`,
        );
      }
    },
    { auto: true },
  ],
  board: [
    async ({ page }, use) => {
      const world = new BoardWorld({
        workspaceId: E2E_WORKSPACE.id,
        members: [E2E_PERSON, OTHER_PERSON],
      });
      world.seedBoard(baselineBoard());
      await installWorkspaceDetails({
        page,
        world,
        workspaceName: E2E_WORKSPACE.name,
      });
      const service = await installBoardService({ page, world });
      await use(world);
      if (service.violations.length > 0) {
        throw new Error(
          `Fora do contrato do board:\n${service.violations.join('\n')}`,
        );
      }
    },
    { auto: true },
  ],
});
