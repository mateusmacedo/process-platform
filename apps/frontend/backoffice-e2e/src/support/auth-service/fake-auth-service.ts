import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { type RefusalParams, ServiceRefusal } from '../service-refusal';
import type { ServiceHandlers } from '../service-types';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'backoffice-bff',
    'openapi',
    'openapi.yaml',
  ),
  id: 'backoffice-bff-sign-in',
};

export const E2E_ACCOUNT = 'conta.sigilosa';
export const E2E_PASSWORD = 'Senha-atual1';
export const E2E_TEMPORARY_PASSWORD = 'Temporaria1!';
export const E2E_NEW_PASSWORD = 'Nova-senha1';
export const E2E_RESET_CODE = '123456';

const PASSWORD_RULE = {
  minLength: 8,
  lowercase: true,
  uppercase: true,
  number: true,
  symbol: true,
};

interface SignInBody {
  readonly account: string;
  readonly password: string;
  readonly returnTo?: string;
}

interface NewPasswordBody {
  readonly password: string;
  readonly returnTo?: string;
}

interface ResetBody {
  readonly account: string;
  readonly code: string;
  readonly password: string;
}

/** O que o BFF simulado sabe de quem entra: a conta, a senha, o passo pendente e o código pedido. */
export class AuthWorld {
  mode: 'panel' | 'provider' = 'panel';
  /** A senha ainda é a temporária: entrar com ela pede a nova. */
  temporary = false;
  password = E2E_PASSWORD;
  codeRequests = 0;
  private passwordStep = false;
  private pendingSession = false;
  private nextRefusal: RefusalParams | null = null;

  constructor(private readonly openSession: () => Promise<void>) {}

  useTemporaryPassword(): void {
    this.temporary = true;
    this.password = E2E_TEMPORARY_PASSWORD;
  }

  /** O próximo envio de senha ou de pedido de código é recusado com isto. */
  refuseNext(refusal: RefusalParams): void {
    this.nextRefusal = refusal;
  }

  takeRefusal(): void {
    const refusal = this.nextRefusal;
    if (refusal !== null) {
      this.nextRefusal = null;
      throw new ServiceRefusal(refusal);
    }
  }

  signIn({ account, password, returnTo }: SignInBody) {
    if (account !== E2E_ACCOUNT || password !== this.password) {
      throw new ServiceRefusal({
        status: 401,
        code: 'invalid_credentials',
        message: 'Não confere.',
      });
    }
    if (this.temporary) {
      this.passwordStep = true;
      return { status: 'new_password_required' };
    }
    return this.signedIn(returnTo);
  }

  replacePassword({ password, returnTo }: NewPasswordBody) {
    if (!this.passwordStep) {
      throw new ServiceRefusal({
        status: 401,
        code: 'password_step_expired',
        message: 'Passo vencido.',
      });
    }
    this.passwordStep = false;
    this.temporary = false;
    this.password = password;
    return this.signedIn(returnTo);
  }

  resetPassword({ code, password }: ResetBody): void {
    if (code.replaceAll(' ', '') !== E2E_RESET_CODE) {
      throw new ServiceRefusal({
        status: 422,
        code: 'invalid_reset_code',
        message: 'Código errado.',
      });
    }
    this.temporary = false;
    this.password = password;
  }

  async settle(): Promise<void> {
    if (this.pendingSession) {
      this.pendingSession = false;
      await this.openSession();
    }
  }

  private signedIn(returnTo: string | undefined) {
    this.pendingSession = true;
    return { status: 'signed_in', returnTo: returnTo ?? '/' };
  }
}

const HANDLERS: ServiceHandlers<AuthWorld> = {
  'get /auth/sign-in': ({ world }) => ({
    status: 200,
    body: { mode: world.mode, passwordRule: PASSWORD_RULE },
  }),
  'post /auth/sign-in': ({ world, body }) => {
    world.takeRefusal();
    return { status: 200, body: world.signIn(body as SignInBody) };
  },
  'post /auth/sign-in/new-password': ({ world, body }) => {
    world.takeRefusal();
    const result = world.replacePassword(body as NewPasswordBody);
    return { status: 200, body: result };
  },
  'post /auth/password-reset/code': ({ world }) => {
    world.takeRefusal();
    world.codeRequests += 1;
    return { status: 204 };
  },
  'post /auth/password-reset': ({ world, body }) => {
    world.takeRefusal();
    world.resetPassword(body as ResetBody);
    return { status: 200, body: { otherSessionsEnded: true } };
  },
};

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

function isAuthFormCall(url: URL): boolean {
  return (
    url.pathname.startsWith('/auth/sign-in') ||
    url.pathname.startsWith('/auth/password-reset')
  );
}

export interface AuthServiceParams {
  readonly page: Page;
  readonly world: AuthWorld;
}

export function installAuthService({
  page,
  world,
}: AuthServiceParams): Promise<ServiceFake> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: HANDLERS,
    owns: ({ url }) => isAuthFormCall(url),
    listensTo: isAuthFormCall,
    prefix: '',
    unavailableCode: 'identity_unavailable',
    settle: () => world.settle(),
  });
}
