import type { Board } from '../model/board';
import {
  createFakeBoardService,
  type FakeBoardService,
} from './board-service-test-kit';
import { BOARD_SEED, WORKSPACE_ID } from './command-store-test-kit';
import type { BoardScope } from './intent-acceptance';
import { createRevisionBook } from './revision-book';
import { boardFromService } from './service-board';
import { withLanePage } from './service-cards';

export interface ScopeSetup {
  readonly service: FakeBoardService;
  readonly scope: BoardScope;
}

/** O serviço simulado com o quadro de Compras e o escopo do quadro aberto, com o caderno de revisões vazio. */
export function setupScope(): ScopeSetup {
  const service = createFakeBoardService();
  service.seed(BOARD_SEED);
  const scope: BoardScope = {
    api: service,
    workspaceId: WORKSPACE_ID,
    boardId: 'b-1',
    revisions: createRevisionBook(),
  };
  return { service, scope };
}

/** O quadro de Compras como a tela o mostra, com a coluna "A fazer" lida. */
export async function loadedBoard(): Promise<Board> {
  const { service } = setupScope();
  const details = await service.board.viewBoard({
    workspaceId: WORKSPACE_ID,
    boardId: 'b-1',
  });
  if (!details.ok) {
    throw new Error('quadro de teste sem leitura');
  }
  const cards = await service.cards.listCards({
    workspaceId: WORKSPACE_ID,
    boardId: 'b-1',
    columnId: 'todo',
  });
  if (!cards.ok) {
    throw new Error('cards de teste sem leitura');
  }
  return withLanePage({
    board: boardFromService(details.value),
    columnId: 'todo',
    cards: cards.value.items,
    page: { kind: 'ready', hasMore: false },
  });
}
