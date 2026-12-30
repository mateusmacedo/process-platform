import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isProcessCall } from '../panel-api-routes';
import { ANALYSIS_HANDLERS } from './analysis-handlers';
import { CONNECTION_HANDLERS } from './connection-handlers';
import { CONTRACT_READING_HANDLERS } from './contract-reading-handlers';
import { DRAFT_HANDLERS } from './draft-handlers';
import { PARTNER_HANDLERS } from './partner-handlers';
import { PROCESS_HANDLERS } from './process-handlers';
import type { ProcessHandlers } from './request';
import { SAMPLE_SET_HANDLERS } from './sample-set-handlers';
import { SCHEMA_CONVERSION_HANDLERS } from './schema-conversion-handlers';
import { VERSION_HANDLERS } from './version-handlers';
import type { ProcessWorld } from './world';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'process',
    'openapi',
    'openapi.yaml',
  ),
  id: 'process',
};
const UNAVAILABLE_CODE = 'process_unavailable';

const HANDLERS: ProcessHandlers = {
  ...PROCESS_HANDLERS,
  ...DRAFT_HANDLERS,
  ...SAMPLE_SET_HANDLERS,
  ...VERSION_HANDLERS,
  ...ANALYSIS_HANDLERS,
  ...CONNECTION_HANDLERS,
  ...PARTNER_HANDLERS,
  ...SCHEMA_CONVERSION_HANDLERS,
  ...CONTRACT_READING_HANDLERS,
};

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

export interface ProcessServiceParams {
  readonly page: Page;
  readonly world: ProcessWorld;
  /** Se a pessoa logada participa do workspace do pedido; sem ele, todos participam. */
  readonly admits?: (workspaceId: string) => boolean;
}

/** O `process` simulado na página: os desvios do contrato achados no caminho. */
export type ProcessService = ServiceFake;

/** Liga o `process` simulado às rotas do BFF que o painel usa, respondendo pelo estado de `world`. */
export function installProcessService({
  page,
  world,
  admits,
}: ProcessServiceParams): Promise<ProcessService> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: HANDLERS,
    owns: isProcessCall,
    unavailableCode: UNAVAILABLE_CODE,
    admits,
  });
}
