import type { ApiResult } from '@/shared/api/api-result';
import type { CardData } from '@/shared/api/board-contract';

import type { Board } from '../model/board';
import { createFakeBoardService } from './board-service-test-kit';
import {
  BOARD_SEED,
  idsIn,
  loadedStore,
  WORKSPACE_ID,
} from './command-store-test-kit';
import {
  acceptCard,
  acceptColumn,
  acceptRemoval,
  acceptSummary,
  type BoardScope,
  localRefusal,
  parentOnScreen,
} from './intent-acceptance';
import {
  boardRevisionKey,
  cardRevisionKey,
  columnRevisionKey,
  createRevisionBook,
} from './revision-book';
import { boardFromService } from './service-board';
import { withLanePage } from './service-cards';

function setup() {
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

async function loadedBoard(): Promise<Board> {
  const { service } = setup();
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
  return withLanePage(boardFromService(details.value), {
    columnId: 'todo',
    cards: cards.value.items,
    page: { kind: 'ready', hasMore: false },
  });
}

function viewCard(
  service: ReturnType<typeof setup>['service'],
  cardId: string,
): Promise<ApiResult<CardData>> {
  return service.cards.viewCard({ workspaceId: WORKSPACE_ID, cardId });
}

describe('parentOnScreen', () => {
  it('devolve o pai, e nada quando o card não tem pai ou não está na tela', async () => {
    const { store } = await loadedStore({
      ...BOARD_SEED,
      columns: [
        {
          id: 'todo',
          name: 'A fazer',
          cards: [
            { id: 'k-a', title: 'Pai' },
            { id: 'k-b', title: 'Filho', parentId: 'k-a' },
          ],
        },
      ],
    });
    const board = store.snapshot().board as Board;

    expect(parentOnScreen(board, 'k-b')).toBe('k-a');
    expect(parentOnScreen(board, 'k-a')).toBeUndefined();
    expect(parentOnScreen(board, 'k-9')).toBeUndefined();
  });
});

describe('localRefusal', () => {
  it('é a recusa que o serviço daria, com o status e o code', () => {
    expect(localRefusal(413, 'attachment_too_large')).toEqual({
      ok: false,
      error: {
        kind: 'unexpected',
        message: 'O servidor deu uma resposta inesperada.',
        status: 413,
        problem: {
          type: 'attachment_too_large',
          title: 'attachment_too_large',
          status: 413,
        },
      },
    });
  });
});

describe('acceptSummary', () => {
  it('anota a revisão do quadro e aplica o resumo', async () => {
    const { service, scope } = setup();
    const board = await loadedBoard();

    const result = await acceptSummary(
      scope,
      service.board.chooseRule({
        workspaceId: WORKSPACE_ID,
        boardId: 'b-1',
        idempotencyKey: 'k',
        rule: 'childInherits',
        enabled: true,
      }),
    );

    expect(scope.revisions.of(boardRevisionKey('b-1'))).toBe(2);
    expect(result.ok && result.value.apply(board).config.rules).toEqual({
      childInherits: true,
    });
  });

  it('repassa a falha sem anotar revisão', async () => {
    const { service, scope } = setup();
    service.failNext('chooseRule', { kind: 'network' });

    const result = await acceptSummary(
      scope,
      service.board.chooseRule({
        workspaceId: WORKSPACE_ID,
        boardId: 'b-1',
        idempotencyKey: 'k',
        rule: 'childInherits',
        enabled: true,
      }),
    );

    expect(result).toMatchObject({ ok: false, error: { kind: 'network' } });
    expect(scope.revisions.of(boardRevisionKey('b-1'))).toBeUndefined();
  });
});

describe('acceptColumn', () => {
  const on = { workspaceId: WORKSPACE_ID, boardId: 'b-1' };

  it('anota a revisão da coluna e devolve o id só quando a intenção criou a coluna', async () => {
    const { service, scope } = setup();
    const created = await acceptColumn({
      scope,
      sent: service.board.addColumn({
        ...on,
        idempotencyKey: 'k-1',
        name: 'Revisão',
      }),
      created: true,
    });
    const renamed = await acceptColumn({
      scope,
      sent: service.board.renameColumn({
        ...on,
        idempotencyKey: 'k-2',
        columnId: 'todo',
        name: 'Fila',
        revision: 1,
      }),
    });

    expect(created.ok && created.value.createdId).toBeDefined();
    expect(renamed.ok && renamed.value.createdId).toBeUndefined();
    expect(scope.revisions.of(columnRevisionKey('todo'))).toBe(2);
  });

  it('repassa a falha', async () => {
    const { service, scope } = setup();

    const result = await acceptColumn({
      scope,
      sent: service.board.renameColumn({
        ...on,
        idempotencyKey: 'k-3',
        columnId: 'nenhuma',
        name: 'X',
      }),
    });

    expect(result).toMatchObject({ ok: false, error: { status: 404 } });
  });
});

describe('acceptRemoval', () => {
  it('aplica a remoção quando o serviço aceita e repassa a falha quando não', async () => {
    const { service } = setup();
    const board = await loadedBoard();
    const apply = vi.fn((current: Board) => ({ ...current, nextNumber: 99 }));
    const on = { workspaceId: WORKSPACE_ID, boardId: 'b-1' };

    const accepted = await acceptRemoval(
      service.board.removeColumn({
        ...on,
        idempotencyKey: 'k-1',
        columnId: 'done',
      }),
      apply,
    );
    const refused = await acceptRemoval(
      service.board.removeColumn({
        ...on,
        idempotencyKey: 'k-2',
        columnId: 'todo',
      }),
      apply,
    );

    expect(accepted.ok && accepted.value.apply(board).nextNumber).toBe(99);
    expect(refused).toMatchObject({ ok: false, error: { status: 409 } });
  });
});

describe('acceptCard', () => {
  it('anota a revisão do card e põe o card no mesmo lugar, sem criar nada', async () => {
    const { service, scope } = setup();
    const board = await loadedBoard();

    const result = await acceptCard({
      scope,
      sent: viewCard(service, 'k-b'),
    });

    expect(scope.revisions.of(cardRevisionKey('k-b'))).toBe(1);
    expect(result.ok && result.value.createdId).toBeUndefined();
    expect(result.ok && result.value.followUp).toBeUndefined();
    expect(result.ok && idsIn(result.value.apply(board), 'todo')).toEqual([
      'k-a',
      'k-b',
      'k-c',
    ]);
  });

  it('devolve o id do card criado e o põe no lugar pedido', async () => {
    const { service, scope } = setup();
    const board = await loadedBoard();

    const result = await acceptCard({
      scope,
      sent: viewCard(service, 'k-c'),
      placement: { kind: 'before', cardId: 'k-a' },
      created: true,
    });

    expect(result.ok && result.value.createdId).toBe('k-c');
    expect(result.ok && idsIn(result.value.apply(board), 'todo')).toEqual([
      'k-c',
      'k-a',
      'k-b',
    ]);
  });

  it('usa o `apply` da intenção no lugar do padrão', async () => {
    const { service, scope } = setup();
    const board = await loadedBoard();

    const result = await acceptCard({
      scope,
      sent: viewCard(service, 'k-a'),
      apply: (current) => ({ ...current, nextNumber: 42 }),
    });

    expect(result.ok && result.value.apply(board).nextNumber).toBe(42);
  });

  it('decide o que reler com o quadro de antes e o card que voltou', async () => {
    const { service, scope } = setup();
    const board = await loadedBoard();
    const followUp = vi.fn((_before: Board, card: CardData) => ({
      cards: [card.id],
    }));

    const result = await acceptCard({
      scope,
      sent: viewCard(service, 'k-a'),
      followUp,
    });

    const next = result.ok ? result.value.followUp?.(board) : undefined;
    expect(next).toEqual({ cards: ['k-a'] });
    expect(followUp).toHaveBeenCalledWith(
      board,
      expect.objectContaining({ id: 'k-a' }),
    );
  });

  it('repassa a falha sem anotar revisão', async () => {
    const { service, scope } = setup();

    const result = await acceptCard({ scope, sent: viewCard(service, 'k-9') });

    expect(result).toMatchObject({ ok: false, error: { status: 404 } });
    expect(scope.revisions.of(cardRevisionKey('k-9'))).toBeUndefined();
  });
});
