import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isBoardCall } from '../panel-api-routes';
import { BINDING_HANDLERS } from './binding-handlers';
import { BOARD_HANDLERS } from './board-handlers';
import { CARD_CONTENT_HANDLERS } from './card-content-handlers';
import { CARD_DETAIL_HANDLERS } from './card-detail-handlers';
import { CARD_HANDLERS } from './card-handlers';
import { CARD_LINK_HANDLERS } from './card-link-handlers';
import { CARD_PROCESS_HANDLERS } from './card-process-handlers';
import { CARD_TREE_HANDLERS } from './card-tree-handlers';
import { COLUMN_HANDLERS } from './column-handlers';
import type { HandlerTable } from './handler';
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

const HANDLERS: HandlerTable = {
  ...BOARD_HANDLERS,
  ...COLUMN_HANDLERS,
  ...CARD_HANDLERS,
  ...CARD_DETAIL_HANDLERS,
  ...CARD_TREE_HANDLERS,
  ...CARD_LINK_HANDLERS,
  ...CARD_CONTENT_HANDLERS,
  ...BINDING_HANDLERS,
  ...CARD_PROCESS_HANDLERS,
};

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
}

/** O `board` simulado na página: o que o painel pede ao serviço pelo BFF e os desvios do contrato achados no caminho. */
export type BoardService = ServiceFake;

/** Liga o `board` simulado às rotas do BFF que o painel usa, respondendo pelo estado de `world`. */
export function installBoardService({
  page,
  world,
}: BoardServiceParams): Promise<BoardService> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: HANDLERS,
    owns: isBoardCall,
    unavailableCode: UNAVAILABLE_CODE,
  });
}
