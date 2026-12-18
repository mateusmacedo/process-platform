import type { ApiResult } from '@/shared/api/api-result';

import type { Board, BoardCard } from '../model/board';
import { testBoard } from '../model/board-test-data';
import {
  boardMembersOf,
  boardSeedOf,
  SCREEN_BOARD_ID,
} from './board-seed-test-data';
import { createFakeBoardService } from './board-service-test-kit';
import { boardFromService } from './service-board';
import { cardFromService } from './service-cards';

const WORKSPACE_ID = 'w-1';
const OWNER: BoardCard = {
  id: 'c1',
  title: 'Dono',
  run: { runId: 'run-1', startPending: false },
};
const CHILD: BoardCard = {
  id: 'c2',
  title: 'Filho',
  parentId: 'c1',
  delegatedTaskId: 'run-1.a-1',
};
const PLAIN = testBoard({
  todo: [OWNER],
  doing: [CHILD],
  rules: { doneWaitsProcess: true, parentWaitsChildren: true },
});
const BOARD: Board = {
  ...PLAIN,
  lanes: PLAIN.lanes.map((lane) =>
    lane.id === 'doing'
      ? { ...lane, wipLimit: 2, wipStrict: true, locked: true }
      : lane,
  ),
  labels: [{ id: 'l1', name: 'Urgente', color: 'danger' }],
  config: {
    ...PLAIN.config,
    keyPrefix: 'OP',
    people: [{ id: 'p-bia', name: 'Bia' }],
  },
};

function acceptedValue<T>(result: ApiResult<T>): T {
  if (!result.ok) {
    throw new Error(`O serviço simulado recusou: ${result.error.kind}`);
  }
  return result.value;
}

describe('semente do serviço simulado a partir do quadro da tela', () => {
  it('devolve à tela as colunas, as regras e as etiquetas do quadro', async () => {
    const service = createFakeBoardService();
    service.seed(boardSeedOf(BOARD));

    const details = acceptedValue(
      await service.board.viewBoard({
        workspaceId: WORKSPACE_ID,
        boardId: SCREEN_BOARD_ID,
      }),
    );
    const read = boardFromService(details);

    expect(read.config.keyPrefix).toBe('OP');
    expect(read.config.doneLaneId).toBe('done');
    expect(read.config.rules).toEqual(BOARD.config.rules);
    expect(read.labels).toEqual(BOARD.labels);
    expect(read.lanes[1]).toEqual(
      expect.objectContaining({ wipLimit: 2, wipStrict: true, locked: true }),
    );
  });

  it('devolve à tela a execução reservada no card e a etapa delegada ao filho', async () => {
    const service = createFakeBoardService();
    service.seed(boardSeedOf(BOARD));

    const owner = acceptedValue(
      await service.cards.viewCard({ workspaceId: WORKSPACE_ID, cardId: 'c1' }),
    );
    const child = acceptedValue(
      await service.cards.viewCard({ workspaceId: WORKSPACE_ID, cardId: 'c2' }),
    );

    expect(cardFromService(owner).run).toEqual(OWNER.run);
    expect(cardFromService(child).delegatedTaskId).toBe('run-1.a-1');
    expect(cardFromService(child).parentId).toBe('c1');
  });

  it('deixa o card arquivado na coluna de onde saiu, marcado com a raiz do que foi arquivado junto', () => {
    const archived: Board = {
      ...BOARD,
      archive: [
        {
          id: 'arq-1',
          archivedAt: '2026-11-20T10:00:00.000Z',
          cards: [{ card: { id: 'old', title: 'Antigo' }, laneId: 'todo' }],
        },
      ],
    };

    const todo = boardSeedOf(archived).columns?.[0];

    expect(todo?.cards?.at(-1)).toEqual(
      expect.objectContaining({
        id: 'old',
        archived: { at: '2026-11-20T10:00:00.000Z', rootId: 'old' },
      }),
    );
  });

  it('leva as pessoas do quadro para os membros do espaço', () => {
    expect(boardMembersOf(BOARD)).toEqual([{ personId: 'p-bia', name: 'Bia' }]);
  });
});
