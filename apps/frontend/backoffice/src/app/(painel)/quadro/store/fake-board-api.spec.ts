import type { ApiResult } from '@/shared/api/api-result';
import {
  boardWithTodo,
  OTHER_BOARD_SEED,
  WORKSPACE_ID,
} from './command-store-test-kit';
import { failureOf, ON_BOARD, setupFake } from './fake-service-test-kit';

describe('rotas do quadro e das colunas do serviço simulado', () => {
  it('lista os quadros em páginas', async () => {
    const { service } = setupFake();
    service.seed(OTHER_BOARD_SEED);
    service.setPageSize(1);

    const first = await service.board.listBoards({ workspaceId: WORKSPACE_ID });
    const second = await service.board.listBoards({
      workspaceId: WORKSPACE_ID,
      cursor: '1',
    });

    expect(service.pageSize()).toBe(1);
    expect(first.ok && first.value.items.map((board) => board.id)).toEqual([
      'b-1',
    ]);
    expect(first.ok && first.value.nextCursor).toBe('1');
    expect(second.ok && second.value.items.map((board) => board.id)).toEqual([
      'b-2',
    ]);
    expect(second.ok && second.value.nextCursor).toBeNull();
  });

  it('cria o quadro com o prefixo pedido ou o padrão, e o remove quando não tem cards', async () => {
    const { service, key } = setupFake();

    const created = await service.board.createBoard({
      workspaceId: WORKSPACE_ID,
      ...key(),
      name: 'Novo',
    });
    const withPrefix = await service.board.createBoard({
      workspaceId: WORKSPACE_ID,
      ...key(),
      name: 'Outro',
      codePrefix: 'OT',
    });
    const withCards = await service.board.removeBoard({
      ...ON_BOARD,
      ...key(),
    });
    const empty = await service.board.removeBoard({
      workspaceId: WORKSPACE_ID,
      boardId: created.ok ? created.value.id : '',
      ...key(),
    });

    expect(created.ok && created.value.codePrefix).toBe('QD');
    expect(withPrefix.ok && withPrefix.value.codePrefix).toBe('OT');
    expect(failureOf(withCards)).toMatchObject({
      status: 409,
      problem: { type: 'board_has_cards' },
    });
    expect(empty.ok).toBe(true);
  });

  it('recusa o 412 de quem edita o quadro e a coluna com a revisão velha', async () => {
    const { service, key } = setupFake();

    const board = await service.board.changeBoard({
      ...ON_BOARD,
      ...key(),
      name: 'X',
      revision: 9,
    });
    const column = await service.board.renameColumn({
      ...ON_BOARD,
      ...key(),
      columnId: 'todo',
      name: 'X',
      revision: 9,
    });

    expect(failureOf(board)).toMatchObject({ kind: 'conflict', status: 412 });
    expect(failureOf(column)).toMatchObject({ kind: 'conflict', status: 412 });
  });

  it('muda o nome e o prefixo do quadro com a revisão certa', async () => {
    const { service, key } = setupFake();

    const changed = await service.board.changeBoard({
      ...ON_BOARD,
      ...key(),
      name: 'Compras 2',
      codePrefix: 'C2',
      revision: 1,
    });

    expect(changed).toMatchObject({
      ok: true,
      value: { name: 'Compras 2', codePrefix: 'C2', revision: 2 },
    });
  });

  it('recusa o limite abaixo da ocupação, aceita o acima e o tira', async () => {
    const { service, key } = setupFake();
    const on = { ...ON_BOARD, columnId: 'todo' };

    const below = await service.board.chooseWipLimit({
      ...on,
      ...key(),
      limit: 2,
      strict: true,
    });
    const above = await service.board.chooseWipLimit({
      ...on,
      ...key(),
      limit: 3,
      strict: true,
    });
    const removed = await service.board.chooseWipLimit({
      ...on,
      ...key(),
      limit: null,
      strict: false,
    });

    expect(failureOf(below)).toMatchObject({
      problem: { type: 'column_wip_below_occupancy' },
    });
    expect(above).toMatchObject({
      ok: true,
      value: { wip: { limit: 3, strict: true } },
    });
    expect(removed).toMatchObject({ ok: true, value: { wip: null } });
  });

  it('não conta o card arquivado na ocupação da coluna nem impede removê-la', async () => {
    const { service, key, onCard } = setupFake(
      boardWithTodo([{ id: 'k-a', title: 'Papel' }]),
    );
    await service.cards.archiveCard({ ...onCard('k-a'), ...key() });

    const view = await service.board.viewBoard(ON_BOARD);
    const removed = await service.board.removeColumn({
      ...ON_BOARD,
      ...key(),
      columnId: 'todo',
    });

    expect(view.ok && view.value.columns[0].cardCount).toBe(0);
    expect(view.ok && view.value.cardCount).toBe(1);
    expect(removed.ok).toBe(true);
  });

  it('recusa mudar o que não existe com o 404', async () => {
    const { service, key } = setupFake();

    const results: ApiResult<unknown>[] = [
      await service.board.viewBoard({ ...ON_BOARD, boardId: 'b-9' }),
      await service.board.lockColumn({
        ...ON_BOARD,
        ...key(),
        columnId: 'c-9',
        locked: true,
      }),
      await service.board.changeCardType({
        ...ON_BOARD,
        ...key(),
        typeId: 't-9',
      }),
    ];

    for (const result of results) {
      expect(failureOf(result)).toMatchObject({
        kind: 'not-found',
        status: 404,
        problem: { type: 'not_found' },
      });
    }
  });
});
