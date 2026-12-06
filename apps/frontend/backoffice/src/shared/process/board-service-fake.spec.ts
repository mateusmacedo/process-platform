import {
  FAKE_WORKSPACE_ID,
  type FakeBoardService,
  fakeBoardService,
} from './board-service-fake';
import { serviceCard } from './board-service-records';

const archivedAt = { at: '2026-11-20T09:00:00.000Z', rootId: 'card-0' };

function service(): FakeBoardService {
  return fakeBoardService({
    boards: [
      {
        id: 'board-1',
        name: 'Vendas',
        columns: [
          {
            id: 'todo',
            cards: [serviceCard({ id: 'card-1', number: 1, title: 'Atender' })],
          },
        ],
        archived: [
          {
            ...serviceCard({ id: 'card-2', number: 2, title: 'Antigo' }),
            archived: archivedAt,
          },
        ],
      },
    ],
  });
}

describe('fakeBoardService', () => {
  it('guarda os cards apontando para o quadro e a coluna deles, e o arquivado com o arquivamento dele', async () => {
    const fake = service();

    const card = await fake.cards.viewCard({
      workspaceId: FAKE_WORKSPACE_ID,
      cardId: 'card-1',
    });
    const archived = await fake.cards.viewCard({
      workspaceId: FAKE_WORKSPACE_ID,
      cardId: 'card-2',
    });

    expect(card).toMatchObject({
      ok: true,
      value: { boardId: 'board-1', columnId: 'todo', archived: null },
    });
    expect(archived).toMatchObject({
      ok: true,
      value: { boardId: 'board-1', archived: archivedAt },
    });
  });

  it('responde 404 aos cards de um quadro ou de uma coluna que não existem', async () => {
    const fake = service();
    const listing = { workspaceId: FAKE_WORKSPACE_ID, columnId: 'todo' };

    const noBoard = await fake.cards.listCards({ ...listing, boardId: 'b-9' });
    const noColumn = await fake.cards.listCards({
      ...listing,
      boardId: 'board-1',
      columnId: 'done',
    });

    expect(noBoard).toMatchObject({ ok: false, error: { kind: 'not-found' } });
    expect(noColumn).toMatchObject({ ok: false, error: { kind: 'not-found' } });
  });

  it('não acha nada noutro workspace', async () => {
    const fake = service();
    const workspaceId = 'ws-2';

    const results = await Promise.all([
      fake.board.listBoards({ workspaceId }),
      fake.board.viewBoard({ workspaceId, boardId: 'board-1' }),
      fake.cards.listCards({
        workspaceId,
        boardId: 'board-1',
        columnId: 'todo',
      }),
      fake.cards.viewCard({ workspaceId, cardId: 'card-1' }),
    ]);

    for (const result of results) {
      expect(result).toMatchObject({ ok: false, error: { kind: 'not-found' } });
    }
  });

  it('faz falhar só a próxima chamada da operação combinada', async () => {
    const fake = service();
    fake.failNext({ operation: 'viewCard', kind: 'server' });

    const list = await fake.board.listBoards({
      workspaceId: FAKE_WORKSPACE_ID,
    });
    const first = await fake.cards.viewCard({
      workspaceId: FAKE_WORKSPACE_ID,
      cardId: 'card-1',
    });
    const second = await fake.cards.viewCard({
      workspaceId: FAKE_WORKSPACE_ID,
      cardId: 'card-1',
    });

    expect(list.ok).toBe(true);
    expect(first).toMatchObject({ ok: false, error: { kind: 'server' } });
    expect(second.ok).toBe(true);
    expect(fake.targetsOf('viewCard')).toEqual(['card-1', 'card-1']);
  });
});
