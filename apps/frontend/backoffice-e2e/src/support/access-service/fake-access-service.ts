import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isAccessCall } from '../panel-api-routes';
import { ServiceRefusal } from '../service-refusal';
import type { ServiceHandler, ServiceHandlers } from '../service-types';
import { ACCESS_HANDLERS } from './access-handlers';
import type { AccessWorld } from './access-world';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'access',
    'openapi',
    'openapi.yaml',
  ),
  id: 'access',
};
const ACCESS_PREFIX = '/access';
const UNAVAILABLE_CODE = 'access_unavailable';
const READ_OPERATION = 'get ';
const BAD_REQUEST = 400;
/**
 * WHY: o `openapi.yaml` gerado declara as respostas de erro de `POST /people/{personId}/deactivation` e de
 * `.../reactivation` com `content: {}`, embora o serviço devolva o `ErrorResponse`; o corpo de erro desses status vale
 * contra o `ErrorResponse` enquanto o contrato não o declara.
 */
const ERROR_SCHEMA = 'ErrorResponse';

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

/** WHY: a recusa que o teste mandou (`failOperation`) vale antes do handler, para a operação que o teste escolheu. */
function withInjectedFailures(
  operation: string,
  handler: ServiceHandler<AccessWorld>,
): ServiceHandler<AccessWorld> {
  return (request) => {
    const failure = request.world.currentFailure(operation);
    if (failure !== null) {
      throw failure;
    }
    return handler(request);
  };
}

/** WHY: como o `access`, a escrita sem `Idempotency-Key` é recusada antes de o comando rodar. */
function withRequiredKey(
  operation: string,
  handler: ServiceHandler<AccessWorld>,
): ServiceHandler<AccessWorld> {
  if (operation.startsWith(READ_OPERATION)) {
    return handler;
  }
  return (request) => {
    if (request.idempotencyKey === null) {
      throw new ServiceRefusal({
        status: BAD_REQUEST,
        code: 'invalid_input',
        message: 'O cabeçalho Idempotency-Key é obrigatório',
      });
    }
    return handler(request);
  };
}

function handlersOf(): ServiceHandlers<AccessWorld> {
  const handlers: Record<string, ServiceHandler<AccessWorld>> = {};
  for (const [operation, handler] of Object.entries(ACCESS_HANDLERS)) {
    handlers[operation] = withInjectedFailures(
      operation,
      withRequiredKey(operation, handler),
    );
  }
  return handlers;
}

export interface AccessServiceParams {
  readonly page: Page;
  readonly world: AccessWorld;
}

/** O `access` simulado na página: os desvios do contrato achados no caminho. */
export type AccessService = ServiceFake;

/**
 * Liga o `access` simulado às rotas `/access/*` do BFF que o painel usa (perfil, pessoas, administração da plataforma,
 * espaços, papéis, diretório e convites), respondendo pelo estado de `world`.
 */
export function installAccessService({
  page,
  world,
}: AccessServiceParams): Promise<AccessService> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: handlersOf(),
    owns: () => true,
    unavailableCode: UNAVAILABLE_CODE,
    prefix: ACCESS_PREFIX,
    listensTo: isAccessCall,
    undeclaredErrorSchema: ERROR_SCHEMA,
  });
}
