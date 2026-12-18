import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isBoardCall } from '../panel-api-routes';
import { AUTOMATION_HANDLERS } from './automation-handlers';
import { BINDING_HANDLERS } from './binding-handlers';
import { BOARD_HANDLERS } from './board-handlers';
import { CARD_CONTENT_HANDLERS } from './card-content-handlers';
import { CARD_DETAIL_HANDLERS } from './card-detail-handlers';
import { CARD_HANDLERS } from './card-handlers';
import { CARD_LINK_HANDLERS } from './card-link-handlers';
import { CARD_PROCESS_HANDLERS } from './card-process-handlers';
import { CARD_TREE_HANDLERS } from './card-tree-handlers';
import { COLUMN_HANDLERS } from './column-handlers';
import type { BoardHandler, HandlerTable } from './handler';
import { admitCapacityWaits } from './run-reactions';
import type { BoardWorld } from './world';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'board',
    'openapi',
    'openapi.yaml',
  ),
  id: 'board',
};
const UNAVAILABLE_CODE = 'board_unavailable';
const READ_PREFIX = 'get ';

function admittingAfter(handler: BoardHandler): BoardHandler {
  return (request) => {
    const answer = handler(request);
    admitCapacityWaits(request.world);
    return answer;
  };
}

/**
 * Depois de cada comando aceito, a vaga que ele abriu admite as esperas da frente, como o stream e o reconciliador do
 * `board` fazem logo depois, fora do pedido: a resposta do comando não muda, e a releitura mostra a entrada.
 */
function withCapacityAdmission(handlers: HandlerTable): HandlerTable {
  const wrapped: Record<string, BoardHandler> = {};
  for (const [key, handler] of Object.entries(handlers)) {
    if (key.startsWith(READ_PREFIX)) {
      wrapped[key] = handler;
    } else {
      wrapped[key] = admittingAfter(handler);
    }
  }
  return wrapped;
}

const HANDLERS: HandlerTable = withCapacityAdmission({
  ...BOARD_HANDLERS,
  ...COLUMN_HANDLERS,
  ...CARD_HANDLERS,
  ...CARD_DETAIL_HANDLERS,
  ...CARD_TREE_HANDLERS,
  ...CARD_LINK_HANDLERS,
  ...CARD_CONTENT_HANDLERS,
  ...AUTOMATION_HANDLERS,
  ...BINDING_HANDLERS,
  ...CARD_PROCESS_HANDLERS,
});

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

export interface BoardServiceParams {
  readonly page: Page;
  readonly world: BoardWorld;
  /** Se a pessoa logada participa do workspace do pedido; sem ele, todos participam. */
  readonly admits?: (workspaceId: string) => boolean;
}

/** O `board` simulado na página: o que o painel pede ao serviço pelo BFF e os desvios do contrato achados no caminho. */
export type BoardService = ServiceFake;

/** Liga o `board` simulado às rotas do BFF que o painel usa, respondendo pelo estado de `world`. */
export function installBoardService({
  page,
  world,
  admits,
}: BoardServiceParams): Promise<BoardService> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: HANDLERS,
    owns: isBoardCall,
    unavailableCode: UNAVAILABLE_CODE,
    admits,
  });
}
