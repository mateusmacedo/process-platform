import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import type { ExecutionWorld } from '../execution/world';
import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isRunCall } from '../panel-api-routes';
import { RUN_HANDLERS } from './run-handlers';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'run',
    'openapi',
    'openapi.yaml',
  ),
  id: 'run',
};
const UNAVAILABLE_CODE = 'run_unavailable';

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

export interface RunServiceParams {
  readonly page: Page;
  readonly world: ExecutionWorld;
  /** Se a pessoa logada participa do workspace do pedido; sem ele, todos participam. */
  readonly admits?: (workspaceId: string) => boolean;
}

/** O `run` simulado na página: os desvios do contrato achados no caminho. */
export type RunService = ServiceFake;

/** Liga o `run` simulado às rotas do BFF que o painel usa (as execuções e a linha do tempo), respondendo pelo estado de `world`. */
export function installRunService({
  page,
  world,
  admits,
}: RunServiceParams): Promise<RunService> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: RUN_HANDLERS,
    owns: isRunCall,
    unavailableCode: UNAVAILABLE_CODE,
    admits,
  });
}
