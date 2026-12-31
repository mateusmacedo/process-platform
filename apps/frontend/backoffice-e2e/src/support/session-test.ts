import { test as base, type Page } from '@playwright/test';
import { AccessWorld } from './access-service/access-world';
import { installAccessService } from './access-service/fake-access-service';
import { AssistanceWorld } from './assistance-service/assistance-world';
import { installAssistanceService } from './assistance-service/fake-assistance-service';
import {
  AuthWorld,
  installAuthService,
} from './auth-service/fake-auth-service';
import {
  baselineBoard,
  E2E_PERSON,
  OTHER_PERSON,
} from './board-service/baseline';
import { installBoardService } from './board-service/fake-board-service';
import { installWorkspaceDetails } from './board-service/workspace-details';
import { BoardWorld } from './board-service/world';
import { ClientEventLog, installClientEvents } from './client-events';
import { ProcessRuns } from './execution/process-runs';
import { EXAMPLE_RUN, PURCHASE_RUN } from './execution/run-scripts';
import type { TaskCaller } from './execution/task-rules';
import { ExecutionWorld } from './execution/world';
import { installWebhookService } from './integration-service/webhook-service';
import { WebhookWorld } from './integration-service/webhook-world';
import { createScenarioSwitch, type ScenarioSwitch } from './mock-scenario';
import { recordNavigations } from './navigation-log';
import type { ServiceFake } from './openapi-service';
import { initialProcess } from './process-documents';
import { installProcessService } from './process-service/fake-process-service';
import { ProcessWorld } from './process-service/world';
import {
  installRealtimeChannel,
  type RealtimeChannelFake,
} from './realtime/realtime-channel';
import { installRunService } from './run-service/fake-run-service';
import { installTaskService } from './task-service/fake-task-service';
import { WorkspaceGrants } from './workspace-grants';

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
  readonly recentWorkspaceIds?: readonly string[];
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

/** As permissões das tarefas no catálogo do `access`: ver, assumir e decidir, e distribuir (reatribuir e ver todas). */
export const TASK_PERMISSIONS: readonly string[] = [
  'tasks:read',
  'tasks:complete',
  'tasks:assign',
];

/** As permissões das execuções no catálogo do `access`: ver, iniciar à mão e pausar, retomar ou cancelar. */
export const EXECUTION_PERMISSIONS: readonly string[] = [
  'executions:read',
  'executions:start',
  'executions:manage',
];

/** A permissão de migrar execuções entre versões no catálogo do `access`. */
export const MIGRATION_PERMISSIONS: readonly string[] = ['executions:migrate'];

/**
 * A pessoa logada por padrão no e2e: administra a plataforma, então vê o menu inteiro, e tem as permissões do quadro,
 * dos processos, das tarefas e das execuções no workspace ativo.
 */
export const SIGNED_IN_ADMIN: BffSessionBody = {
  user: { displayName: E2E_PERSON.name, personId: E2E_PERSON.personId },
  platformAdmin: true,
  workspaces: [
    {
      ...E2E_WORKSPACE,
      permissions: [
        ...BOARD_PERMISSIONS,
        ...PROCESS_PERMISSIONS,
        ...TASK_PERMISSIONS,
        ...EXECUTION_PERMISSIONS,
        ...MIGRATION_PERMISSIONS,
      ],
    },
  ],
};

export interface MemberSessionParams {
  readonly person: { readonly personId: string; readonly name: string };
  readonly permissions: readonly string[];
}

/** A sessão de uma pessoa que não administra a plataforma, com estas permissões no workspace ativo. */
export function memberSession({
  person,
  permissions,
}: MemberSessionParams): BffSessionBody {
  return {
    user: { displayName: person.name, personId: person.personId },
    platformAdmin: false,
    workspaces: [{ ...E2E_WORKSPACE, permissions: [...permissions] }],
  };
}

/**
 * A segunda pessoa do workspace (`OTHER_PERSON`), para o teste de duas pessoas: vê, assume e decide tarefas e lê o
 * quadro e as execuções, mas não distribui as tarefas (`tasks:assign`) nem administra a plataforma. Sem papel até o
 * teste dar um (`board.giveRoles`).
 */
export const SIGNED_IN_OTHER_PERSON: BffSessionBody = memberSession({
  person: OTHER_PERSON,
  permissions: [
    ...BOARD_PERMISSIONS,
    'tasks:read',
    'tasks:complete',
    'executions:read',
  ],
});

const SESSION_ROUTE = '**/auth/session';
const SIGN_OUT_ROUTE = '**/auth/logout';

/**
 * WHY: toda tela grava o último espaço da pessoa ao abrir, e só o teste que pede o `access` tem quem responda. O
 * `access` simulado é ligado depois e vale sobre esta rota.
 */
const RECENT_WORKSPACE_ROUTE = '**/access/me/recent-workspaces/*';
/** WHY: sem sessão o BFF responde 401 antes do serviço; no fake, quem não está logado não tem permissão nenhuma. */
const SIGNED_OUT_PERSON = 'person-signed-out';

/**
 * WHY: o `proxy.ts` do painel manda para `/entrar`, já no servidor, quem chega sem cookie de sessão. O nome é o que o
 * BFF grava sem o prefixo `__Host-`; o valor não significa nada, porque o painel só confere a presença.
 */
const SESSION_COOKIE = 'bo_refresh';
const SESSION_COOKIE_VALUE = 'e2e';

export interface SessionFixtures {
  /**
   * Troca a pessoa logada nas próximas leituras da sessão, ou `null` para ninguém logado (401 e sem o cookie de
   * sessão). Os serviços simulados passam a responder como a essa pessoa: o `task` lê dela as permissões e, do
   * `access` simulado, os papéis.
   */
  readonly signIn: (body: BffSessionBody | null) => Promise<void>;
  /**
   * O `process` simulado no navegador, já com o `process-1` da base do e2e: semeie e leia por ele. Liga sozinho em todo
   * teste, e o teste falha se a tela pedir ou o fake responder algo fora do OpenAPI do `process`.
   */
  readonly processes: ProcessWorld;
  /** Liga `slow`, `error` ou `unavailable` só nas chamadas da página do teste à API do painel (todos os serviços). */
  readonly mockScenario: ScenarioSwitch;
  /**
   * O `board` simulado no navegador, já com o quadro principal da base: semeie e leia por ele. Liga sozinho em todo
   * teste, e o teste falha se a tela pedir ou o fake responder algo fora do OpenAPI do `board`.
   */
  readonly board: BoardWorld;
  /**
   * O `run` e o `task` simulados no navegador, ligados ao `board` e ao `process` do mesmo teste, já com o roteiro do
   * processo da base e do "Pedido de compra": roteirize e leia por ele. Liga sozinho em todo teste, e o teste falha se
   * a tela pedir ou o fake responder algo fora do OpenAPI do `run` ou do `task`.
   */
  readonly runs: ProcessRuns;
  /**
   * Quem participa de cada workspace para os serviços simulados: por padrão, a pessoa logada participa de todos;
   * `revoke` a tira de um, e os quatro serviços recusam com `403 forbidden` o que ela pedir nele.
   */
  readonly grants: WorkspaceGrants;
  /**
   * O canal de tempo real do BFF simulado: a página abre a conexão e recebe `ready`; o teste manda `change` e `reset`,
   * derruba (`drop`) e restabelece (`restore`) a conexão. Liga sozinho em todo teste, e o teste falha se a página pedir
   * ou o teste mandar algo fora do OpenAPI do BFF.
   */
  readonly realtime: RealtimeChannelFake;
  /**
   * O relato de erro do navegador que o BFF recebe: leia por ele o que o painel contou. Liga sozinho em todo teste, e o
   * teste falha se a página relatar algo fora do OpenAPI do BFF.
   */
  readonly clientEvents: ClientEventLog;
  /**
   * O `access` simulado no navegador (`/access/*`): semeie e leia por ele. Só liga no teste que o pede (as rotas dele
   * valem sobre as do `board`, que respondem `GET /access/workspaces/{id}` do workspace ativo), e o teste falha se a
   * tela pedir ou o fake responder algo fora do OpenAPI do `access`.
   */
  readonly access: AccessWorld;
  readonly integration: WebhookWorld;
  /**
   * O `assistance` simulado no navegador, com todo espaço nunca configurado: semeie e leia por ele. Liga sozinho em
   * todo teste, e o teste falha se a tela pedir ou o fake responder algo fora do OpenAPI do `assistance`.
   */
  readonly assistance: AssistanceWorld;
  /**
   * As rotas de entrar e de recuperar a senha do BFF (`/auth/sign-in*` e `/auth/password-reset*`). Liga sozinho em
   * todo teste, e o teste falha se a tela pedir ou o fake responder algo fora do OpenAPI do BFF. Quem entra por ela
   * passa a ser a pessoa de `SIGNED_IN_ADMIN`.
   */
  readonly auth: AuthWorld;
}

/** A sessão de teste em curso: quem o `/auth/session` simulado devolve agora. */
class SignedInSession {
  body: BffSessionBody | null;

  constructor(body: BffSessionBody | null) {
    this.body = body;
  }
}

interface HiddenFixtures {
  readonly navigations: undefined;
  readonly session: SignedInSession;
}

interface CallerSource {
  readonly session: SignedInSession;
  readonly board: BoardWorld;
}

/** Quem pede ao `task` agora: a pessoa da sessão, as permissões dela no workspace ativo e os papéis dela lá. */
function callerOf({ session, board }: CallerSource): TaskCaller {
  const { body } = session;
  if (body === null) {
    return {
      personId: SIGNED_OUT_PERSON,
      permissions: new Set(),
      roles: new Set(),
    };
  }
  const personId = body.user.personId ?? board.actor;
  const workspace = body.workspaces.find(
    (candidate) => candidate.id === board.workspaceId,
  );
  const member = board.members.find(
    (candidate) => candidate.personId === personId,
  );
  return {
    personId,
    permissions: new Set(workspace?.permissions ?? []),
    roles: new Set(member?.roles ?? []),
  };
}

interface ContractCheck {
  readonly service: string;
  readonly fake: ServiceFake;
}

function requireContract({ service, fake }: ContractCheck): void {
  if (fake.violations.length > 0) {
    throw new Error(
      `Fora do contrato do ${service}:\n${fake.violations.join('\n')}`,
    );
  }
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
 * `SIGNED_IN_ADMIN` já logada (e o cookie de sessão gravado) antes de a página carregar, e o `board`, o `process`, o
 * `run` e o `task` simulados em memória.
 */
export const test = base.extend<SessionFixtures & HiddenFixtures>({
  navigations: [
    async ({ page }, use, testInfo) => {
      const attachWhenFailed = await recordNavigations(page, testInfo);
      await use(undefined);
      await attachWhenFailed();
    },
    { auto: true },
  ],
  session: [
    async ({ page, baseURL }, use) => {
      const session = new SignedInSession(SIGNED_IN_ADMIN);
      await answerSession({ page, baseURL, body: session.body });
      await page.route(SIGN_OUT_ROUTE, async (route) => {
        session.body = null;
        await answerSession({ page, baseURL, body: null });
        await route.fulfill({ status: 204 });
      });
      await page.route(RECENT_WORKSPACE_ROUTE, (route) =>
        route.fulfill({ status: 204 }),
      );
      await use(session);
    },
    { auto: true },
  ],
  signIn: async ({ page, baseURL, session }, use) => {
    await use(async (body) => {
      session.body = body;
      await answerSession({ page, baseURL, body });
    });
  },
  auth: [
    async ({ page, signIn }, use) => {
      const world = new AuthWorld(() => signIn(SIGNED_IN_ADMIN));
      const service = await installAuthService({ page, world });
      await use(world);
      requireContract({ service: 'backoffice-bff', fake: service });
    },
    { auto: true },
  ],
  mockScenario: async ({ page }, use) => {
    await use(createScenarioSwitch(page));
  },
  grants: async ({ session }, use) => {
    await use(new WorkspaceGrants(() => session.body?.user.personId ?? null));
  },
  realtime: [
    async ({ page, session }, use) => {
      const channel = await installRealtimeChannel({
        page,
        workspaceId: E2E_WORKSPACE.id,
        signedIn: () => session.body !== null,
      });
      await use(channel);
      channel.restore();
      requireContract({ service: 'backoffice-bff', fake: channel });
    },
    { auto: true },
  ],
  clientEvents: [
    async ({ page }, use) => {
      const log = new ClientEventLog();
      const service = await installClientEvents({ page, log });
      await use(log);
      requireContract({ service: 'backoffice-bff', fake: service });
    },
    { auto: true },
  ],
  processes: [
    async ({ page, grants }, use) => {
      const world = new ProcessWorld({
        workspaceId: E2E_WORKSPACE.id,
        author: E2E_PERSON.name,
      });
      world.seed(initialProcess());
      const service = await installProcessService({
        page,
        world,
        admits: (workspaceId) => grants.admits(workspaceId),
      });
      await use(world);
      await stopRoutes(page);
      requireContract({ service: 'process', fake: service });
    },
    { auto: true },
  ],
  board: [
    async ({ page, grants }, use) => {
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
      const service = await installBoardService({
        page,
        world,
        admits: (workspaceId) => grants.admits(workspaceId),
      });
      await use(world);
      requireContract({ service: 'board', fake: service });
    },
    { auto: true },
  ],
  runs: [
    async ({ page, board, processes, session, grants }, use) => {
      const world = new ExecutionWorld({
        workspaceId: E2E_WORKSPACE.id,
        board,
        processes,
        caller: () => callerOf({ session, board }),
      });
      const runs = new ProcessRuns(world);
      runs.script(EXAMPLE_RUN);
      runs.script(PURCHASE_RUN);
      board.connectExecution(runs);
      const admits = (workspaceId: string) => grants.admits(workspaceId);
      const runService = await installRunService({ page, world, admits });
      const taskService = await installTaskService({ page, world, admits });
      await use(runs);
      requireContract({ service: 'run', fake: runService });
      requireContract({ service: 'task', fake: taskService });
    },
    { auto: true },
  ],
  integration: [
    async ({ page, grants }, use) => {
      const world = new WebhookWorld({ workspaceId: E2E_WORKSPACE.id });
      const service = await installWebhookService({
        page,
        world,
        admits: (workspaceId) => grants.admits(workspaceId),
      });
      await use(world);
      requireContract({ service: 'integration', fake: service });
    },
    { auto: true },
  ],
  assistance: [
    async ({ page, grants, realtime }, use) => {
      const world = new AssistanceWorld(({ id, workspaceId, revision }) =>
        realtime.change({
          resource: { type: 'suggestion', id, revision },
          scope: {},
          workspaceId,
        }),
      );
      const service = await installAssistanceService({
        page,
        world,
        admits: (workspaceId) => grants.admits(workspaceId),
      });
      await use(world);
      requireContract({ service: 'assistance', fake: service });
    },
    { auto: true },
  ],
  access: async ({ page }, use) => {
    const world = new AccessWorld();
    const service = await installAccessService({ page, world });
    await use(world);
    await stopRoutes(page);
    requireContract({ service: 'access', fake: service });
  },
});
