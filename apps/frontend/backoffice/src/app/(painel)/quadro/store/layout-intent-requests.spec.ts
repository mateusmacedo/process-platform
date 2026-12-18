import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  laneOf,
  loadedStore,
  methodsSince,
  WORKSPACE_ID,
} from './command-store-test-kit';

describe('sendLayoutIntent: colunas', () => {
  it('acrescenta a coluna e devolve o id dela', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({ kind: 'add-column', name: 'Revisão' });

    const columnId = outcome.kind === 'done' ? outcome.createdId : undefined;
    expect(store.snapshot().board?.lanes.at(-1)).toMatchObject({
      id: columnId,
      title: 'Revisão',
    });
  });

  it('esconde e mostra a coluna', async () => {
    const { service, store } = await loadedStore();

    await store.send({ kind: 'show-column', columnId: 'doing', hidden: true });
    const hidden = laneOf({
      board: store.snapshot().board,
      laneId: 'doing',
    })?.hidden;
    await store.send({ kind: 'show-column', columnId: 'doing', hidden: false });

    expect(hidden).toBe(true);
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'doing' })?.hidden,
    ).toBe(false);
    expect(service.calls.at(-1)?.method).toBe('showColumn');
  });

  it('trava e destrava a coluna', async () => {
    const { store } = await loadedStore();

    await store.send({ kind: 'lock-column', columnId: 'doing', locked: true });
    const locked = laneOf({
      board: store.snapshot().board,
      laneId: 'doing',
    })?.locked;
    await store.send({ kind: 'lock-column', columnId: 'doing', locked: false });

    expect(locked).toBe(true);
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'doing' })?.locked,
    ).toBe(false);
  });

  it('põe o limite rígido na coluna e o tira', async () => {
    const { store } = await loadedStore();

    await store.send({
      kind: 'wip-limit',
      columnId: 'todo',
      limit: 5,
      strict: true,
    });
    const limited = laneOf({ board: store.snapshot().board, laneId: 'todo' });
    await store.send({
      kind: 'wip-limit',
      columnId: 'todo',
      limit: null,
      strict: true,
    });

    expect(limited).toMatchObject({ wipLimit: 5, wipStrict: true });
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'todo' }),
    ).toMatchObject({
      wipLimit: undefined,
      wipStrict: undefined,
    });
  });

  it('recusa o limite abaixo da ocupação da coluna e devolve a coluna como estava', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'wip-limit',
      columnId: 'todo',
      limit: 1,
      strict: false,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.column_wip_below_occupancy,
    });
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'todo' })?.wipLimit,
    ).toBeUndefined();
  });

  it('move a coluna para a posição pedida', async () => {
    const { store } = await loadedStore();

    await store.send({ kind: 'move-column', columnId: 'done', index: 0 });

    expect(store.snapshot().board?.lanes.map((lane) => lane.id)).toEqual([
      'done',
      'todo',
      'doing',
    ]);
  });

  it('no 412 da coluna, relê as colunas e a nova tentativa passa com a revisão nova', async () => {
    const { service, store } = await loadedStore();
    await service.board.renameColumn({
      workspaceId: WORKSPACE_ID,
      boardId: 'b-1',
      columnId: 'todo',
      idempotencyKey: 'por-fora',
      name: 'Por fora',
      revision: 1,
    });

    const refused = await store.send({
      kind: 'rename-column',
      columnId: 'todo',
      name: 'Fila',
    });
    const reread = laneOf({
      board: store.snapshot().board,
      laneId: 'todo',
    })?.title;
    const retried = await store.send({
      kind: 'rename-column',
      columnId: 'todo',
      name: 'Fila',
    });

    expect(refused).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.precondition_failed,
    });
    expect(reread).toBe('Por fora');
    expect(retried.kind).toBe('done');
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'todo' })?.title,
    ).toBe('Fila');
  });

  it('recusa renomear a coluna que não existe', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'rename-column',
      columnId: 'nenhuma',
      name: 'X',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
    expect(methodsSince({ service, after: before })).toEqual(['renameColumn']);
  });
});

describe('sendLayoutIntent: quadro', () => {
  it('escolhe e tira a coluna de conclusão', async () => {
    const { store } = await loadedStore();

    await store.send({ kind: 'done-column', columnId: 'done' });
    const chosen = store.snapshot().board?.config.doneLaneId;
    await store.send({ kind: 'done-column', columnId: null });

    expect(chosen).toBe('done');
    expect(store.snapshot().board?.config.doneLaneId).toBeUndefined();
  });

  it('liga e desliga a regra do quadro', async () => {
    const { store } = await loadedStore();

    await store.send({
      kind: 'rule',
      rule: 'parentWaitsChildren',
      enabled: true,
    });
    await store.send({
      kind: 'rule',
      rule: 'doneWaitsBlockers',
      enabled: true,
    });
    const both = store.snapshot().board?.config.rules;
    await store.send({
      kind: 'rule',
      rule: 'parentWaitsChildren',
      enabled: false,
    });

    expect(both).toEqual({
      parentWaitsChildren: true,
      doneWaitsBlockers: true,
    });
    expect(store.snapshot().board?.config.rules).toEqual({
      doneWaitsBlockers: true,
    });
  });

  it('muda o prefixo do código com a revisão do quadro, e a seguinte leva a revisão nova', async () => {
    const { service, store } = await loadedStore();

    await store.send({ kind: 'code-prefix', codePrefix: 'CMP' });
    const first = service.calls.at(-1)?.revision;
    await store.send({ kind: 'code-prefix', codePrefix: 'COM' });

    expect(first).toBe(1);
    expect(service.calls.at(-1)?.revision).toBe(2);
    expect(store.snapshot().board?.config.keyPrefix).toBe('COM');
  });
});
