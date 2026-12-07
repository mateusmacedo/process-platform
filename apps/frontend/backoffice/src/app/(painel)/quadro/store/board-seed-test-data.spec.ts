import type { ApiResult } from '@/shared/api/api-result';

import type { Board } from '../model/board';
import {
  boardProcess,
  delegatedPair,
  processBoard,
} from '../model/process-test-data';
import {
  boardMembersOf,
  boardSeedOf,
  SCREEN_BOARD_ID,
} from './board-seed-test-data';
import { createFakeBoardService } from './board-service-test-kit';
import { boardFromService } from './service-board';
import { cardFromService } from './service-cards';

const WORKSPACE_ID = 'w-1';
const PAIR = delegatedPair({ ownerId: 'c1', childId: 'c2', stepRef: 'a' });
const PLAIN = processBoard({
  todo: [PAIR.owner],
  doing: [PAIR.child],
  rules: { doneWaitsProcess: true, childInherits: true },
  processes: [boardProcess()],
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
    startBindings: [{ id: 's1', laneId: 'doing', process: boardProcess() }],
  },
};

function acceptedValue<T>(result: ApiResult<T>): T {
  if (!result.ok) {
    throw new Error(`O serviço simulado recusou: ${result.error.kind}`);
  }
  return result.value;
}

describe('semente do serviço simulado a partir do quadro da tela', () => {
  it('devolve à tela as colunas, as regras, as etiquetas e os campos de transição do quadro', async () => {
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
    expect(read.config.startBindings).toEqual(BOARD.config.startBindings);
    expect(read.processes).toEqual(BOARD.processes);
    expect(read.labels).toEqual(BOARD.labels);
    expect(read.lanes[1]).toEqual(
      expect.objectContaining({ wipLimit: 2, wipStrict: true, locked: true }),
    );
  });

  it('devolve à tela o processo do card e a etapa delegada ao filho', async () => {
    const service = createFakeBoardService();
    service.seed(boardSeedOf(BOARD));

    const owner = acceptedValue(
      await service.cards.viewCard({ workspaceId: WORKSPACE_ID, cardId: 'c1' }),
    );
    const child = acceptedValue(
      await service.cards.viewCard({ workspaceId: WORKSPACE_ID, cardId: 'c2' }),
    );

    expect(cardFromService(owner).process).toEqual(PAIR.owner.process);
    expect(cardFromService(child).stepOf).toEqual(PAIR.child.stepOf);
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
