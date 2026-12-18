import type { Board } from '../model/board';
import {
  BOARD_SEED,
  loadedStore,
  WORKSPACE_ID,
} from './command-store-test-kit';
import {
  acceptColumn,
  acceptRemoval,
  acceptSummary,
  localRefusal,
  parentOnScreen,
} from './intent-acceptance';
import { loadedBoard, setupScope } from './intent-acceptance-test-kit';
import { boardRevisionKey, columnRevisionKey } from './revision-book';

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

    expect(parentOnScreen({ board, cardId: 'k-b' })).toBe('k-a');
    expect(parentOnScreen({ board, cardId: 'k-a' })).toBeUndefined();
    expect(parentOnScreen({ board, cardId: 'k-9' })).toBeUndefined();
  });
});

describe('localRefusal', () => {
  it('é a recusa que o serviço daria, com o status e o code', () => {
    expect(localRefusal({ status: 413, code: 'attachment_too_large' })).toEqual(
      {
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
      },
    );
  });
});

describe('acceptSummary', () => {
  it('anota a revisão do quadro e aplica o resumo', async () => {
    const { service, scope } = setupScope();
    const board = await loadedBoard();

    const result = await acceptSummary({
      scope,
      sent: service.board.chooseRule({
        workspaceId: WORKSPACE_ID,
        boardId: 'b-1',
        idempotencyKey: 'k',
        rule: 'parentWaitsChildren',
        enabled: true,
      }),
    });

    expect(scope.revisions.of(boardRevisionKey('b-1'))).toBe(2);
    expect(result.ok && result.value.apply(board).config.rules).toEqual({
      parentWaitsChildren: true,
    });
  });

  it('repassa a falha sem anotar revisão', async () => {
    const { service, scope } = setupScope();
    service.failNext({ method: 'chooseRule', failure: { kind: 'network' } });

    const result = await acceptSummary({
      scope,
      sent: service.board.chooseRule({
        workspaceId: WORKSPACE_ID,
        boardId: 'b-1',
        idempotencyKey: 'k',
        rule: 'parentWaitsChildren',
        enabled: true,
      }),
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'network' } });
    expect(scope.revisions.of(boardRevisionKey('b-1'))).toBeUndefined();
  });
});

describe('acceptColumn', () => {
  const on = { workspaceId: WORKSPACE_ID, boardId: 'b-1' };

  it('anota a revisão da coluna e devolve o id só quando a intenção criou a coluna', async () => {
    const { service, scope } = setupScope();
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
    const { service, scope } = setupScope();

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
    const { service } = setupScope();
    const board = await loadedBoard();
    const apply = vi.fn((current: Board) => ({ ...current, nextNumber: 99 }));
    const on = { workspaceId: WORKSPACE_ID, boardId: 'b-1' };

    const accepted = await acceptRemoval({
      sent: service.board.removeColumn({
        ...on,
        idempotencyKey: 'k-1',
        columnId: 'done',
      }),
      apply,
    });
    const refused = await acceptRemoval({
      sent: service.board.removeColumn({
        ...on,
        idempotencyKey: 'k-2',
        columnId: 'todo',
      }),
      apply,
    });

    expect(accepted.ok && accepted.value.apply(board).nextNumber).toBe(99);
    expect(refused).toMatchObject({ ok: false, error: { status: 409 } });
  });
});
