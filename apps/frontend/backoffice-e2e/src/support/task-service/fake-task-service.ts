import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import type { ExecutionWorld } from '../execution/world';
import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isTaskCall } from '../panel-api-routes';
import { TASK_HANDLERS } from './task-handlers';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'task',
    'openapi',
    'openapi.yaml',
  ),
  id: 'task',
};
const UNAVAILABLE_CODE = 'task_unavailable';

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

export interface TaskServiceParams {
  readonly page: Page;
  readonly world: ExecutionWorld;
  /** Se a pessoa logada participa do workspace do pedido; sem ele, todos participam. */
  readonly admits?: (workspaceId: string) => boolean;
}

/** O `task` simulado na página: os desvios do contrato achados no caminho. */
export type TaskService = ServiceFake;

/**
 * Liga o `task` simulado às rotas do BFF que o painel usa (as tarefas, a caixa da pessoa, assumir, devolver,
 * reatribuir, alterar a prioridade e decidir), respondendo pelo estado de `world` e por quem está logado.
 */
export function installTaskService({
  page,
  world,
  admits,
}: TaskServiceParams): Promise<TaskService> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: TASK_HANDLERS,
    owns: isTaskCall,
    unavailableCode: UNAVAILABLE_CODE,
    admits,
  });
}
